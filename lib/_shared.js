import { randomUUID } from "node:crypto";
import { neon } from "@neondatabase/serverless";
import { S3Client, PutObjectCommand, GetObjectCommand, HeadObjectCommand, DeleteObjectCommand, PutBucketCorsCommand } from "@aws-sdk/client-s3";
import { getSignedUrl } from "@aws-sdk/s3-request-presigner";

export function json(res, status, data) {
  res.statusCode = status;
  res.setHeader("content-type", "application/json; charset=utf-8");
  res.setHeader("cache-control", "no-store");
  res.end(JSON.stringify(data));
}
export const newId = () => randomUUID().replaceAll("-", "");

function database() {
  if (!process.env.DATABASE_URL) throw new Error("Neon database is not configured.");
  return neon(process.env.DATABASE_URL);
}
function storage() {
  const required = ["AWS_ACCESS_KEY_ID","AWS_SECRET_ACCESS_KEY","AWS_ENDPOINT_URL_S3","AWS_REGION","AWS_BUCKET"];
  for (const key of required) if (!process.env[key]) throw new Error("Neon Object Storage is missing " + key + ".");
  return new S3Client({
    region: process.env.AWS_REGION,
    endpoint: process.env.AWS_ENDPOINT_URL_S3,
    forcePathStyle: true,
    credentials: { accessKeyId: process.env.AWS_ACCESS_KEY_ID, secretAccessKey: process.env.AWS_SECRET_ACCESS_KEY }
  });
}
async function streamToBuffer(body, maxBytes = 50 * 1024 * 1024) {
  const chunks = [];
  let size = 0;
  for await (const chunk of body) {
    const part = Buffer.from(chunk);
    size += part.length;
    if (size > maxBytes) throw new Error("Uploaded project ZIP exceeds 50 MB.");
    chunks.push(part);
  }
  return Buffer.concat(chunks, size);
}
async function ensureBucketCors(client) {
  await client.send(new PutBucketCorsCommand({
    Bucket: process.env.AWS_BUCKET,
    CORSConfiguration: {
      CORSRules: [{
        AllowedOrigins: [
          "https://apk-compiler-sdcompaniesugs-projects.vercel.app",
          "https://apk-compiler-ten.vercel.app",
          "https://apk-compiler-ug.vercel.app",
          "https://apk-compiler-j8dr9eirw-sdcompaniesugs-projects.vercel.app"
        ],
        AllowedMethods: ["PUT","HEAD"],
        AllowedHeaders: ["*"],
        ExposeHeaders: ["ETag"],
        MaxAgeSeconds: 3600
      }]
    }
  }));
}
export async function createUpload(id, filename, userId) {
  if (!/\.zip$/i.test(String(filename || ""))) throw new Error("Choose a .zip project file.");
  const key = "uploads/" + id + ".zip";
  const client = storage();
  await ensureBucketCors(client);
  const uploadUrl = await getSignedUrl(client, new PutObjectCommand({
    Bucket: process.env.AWS_BUCKET, Key: key, ContentType: "application/zip"
  }), { expiresIn: 900 });
  const sql = database();
  const inserted = await sql.query(
    "INSERT INTO build_jobs (id,user_id,state,output_kind,upload_key,source_filename,user_hidden,created_at,updated_at,expires_at) VALUES ($1,$2,'queued','apk',$3,$4,false,now(),now(),now()+interval '24 hours') ON CONFLICT (id) DO UPDATE SET upload_key=EXCLUDED.upload_key,source_filename=EXCLUDED.source_filename,user_hidden=false,updated_at=now() WHERE build_jobs.user_id=EXCLUDED.user_id RETURNING id",
    [id,userId,key,String(filename || "project.zip").slice(0,180)]
  );
  if (!inserted.length) {
    const error = new Error("Could not reserve this upload for your account.");
    error.statusCode = 409;
    throw error;
  }
  return { pathname:key,uploadUrl,validUntil:Date.now()+15*60*1000,maxBytes:50*1024*1024 };
}
export async function archiveAndStartBuild(zip,filename,output = "apk",userId) {
  if (!/\.zip$/i.test(String(filename || ""))) throw new Error("Choose a .zip project file.");
  if (!Buffer.isBuffer(zip) || zip.length < 22 || zip.length > 50 * 1024 * 1024) throw new Error("Project ZIP must be between 22 bytes and 50 MB.");
  if (!["apk","aab","both","release-apk","release-aab","release-both"].includes(output)) throw new Error("Choose a supported debug or release output.");
  const id = newId();
  const key = "uploads/" + id + ".zip";
  const client = storage();
  await client.send(new PutObjectCommand({Bucket:process.env.AWS_BUCKET,Key:key,Body:zip,ContentType:"application/zip"}));
  const sql = database();
  try {
    const rows = await sql.query(
      "INSERT INTO build_jobs (id,user_id,state,output_kind,upload_key,source_filename,user_hidden,created_at,updated_at,expires_at) VALUES ($1,$2,'queued',$3,$4,$5,false,now(),now(),now()+interval '24 hours') RETURNING id",
      [id,userId,output,key,String(filename || "project.zip").slice(0,180)]
    );
    if (!rows.length) throw new Error("Could not archive the uploaded source ZIP.");
  } catch (error) {
    try { await client.send(new DeleteObjectCommand({Bucket:process.env.AWS_BUCKET,Key:key})); } catch {}
    throw error;
  }
  return await startBuildFromBlob(key,output,userId);
}

export async function startBuildFromBlob(pathname, output = "apk", userId) {
  if (typeof pathname !== "string" || !/^uploads\/[a-f0-9]{32}\.zip$/.test(pathname)) throw new Error("Invalid uploaded project reference.");
  if (!["apk","aab","both","release-apk","release-aab","release-both"].includes(output)) throw new Error("Choose a supported debug or release output.");
  const id = pathname.split("/")[1].replace(/\.zip$/,"");
  const sql = database();
  const rows = await sql.query("SELECT id,state,upload_key FROM build_jobs WHERE id=$1 AND user_id=$2 LIMIT 1",[id,userId]);
  if (!rows.length || rows[0].upload_key !== pathname) throw new Error("Uploaded project was not found or has expired.");
  const client = storage();
  const head = await client.send(new HeadObjectCommand({Bucket:process.env.AWS_BUCKET,Key:pathname}));
  if (!Number.isFinite(head.ContentLength) || head.ContentLength < 22 || head.ContentLength > 50*1024*1024) throw new Error("Uploaded project ZIP must be between 22 bytes and 50 MB.");
  const token = process.env.GITHUB_ACTIONS_TOKEN;
  const repository = process.env.GITHUB_ACTIONS_REPOSITORY || "SDcompaniesug/APK-Compiler";
  const [owner, repo] = repository.split("/");
  if (!token || !owner || !repo) throw new Error("GitHub Actions is not configured. Set GITHUB_ACTIONS_TOKEN and GITHUB_ACTIONS_REPOSITORY.");
  const claimed = await sql.query("UPDATE build_jobs SET state='building',output_kind=$1,error=NULL,artifacts=NULL,updated_at=now(),expires_at=now()+interval '7 days' WHERE id=$2 AND user_id=$3 AND state IN ('queued','failed') RETURNING id",[output,id,userId]);
  if (!claimed.length) throw new Error("This build has already been started or cannot be restarted.");
  const response = await fetch("https://api.github.com/repos/"+owner+"/"+repo+"/dispatches",{
    method:"POST",
    headers:{Authorization:"Bearer "+token,Accept:"application/vnd.github+json","X-GitHub-Api-Version":"2022-11-28","Content-Type":"application/json"},
    body:JSON.stringify({event_type:"android-build",client_payload:{job_id:id,output}})
  });
  if (!response.ok) {
    const detail=(await response.text()).slice(0,1000);
    await sql.query("UPDATE build_jobs SET state='failed',error=$1,updated_at=now() WHERE id=$2 AND user_id=$3",["GitHub Actions dispatch failed ("+response.status+"): "+detail,id,userId]);
    throw new Error("Could not start GitHub Actions build. Check the repository Actions permission and GITHUB_ACTIONS_TOKEN.");
  }
  return {jobId:id,state:"building",statusUrl:"/api/status?id="+id,runner:"github-actions"};
}
export async function getBuild(id,userId) {
  if (!/^[a-f0-9]{32}$/.test(id || "")) throw new Error("Invalid job ID.");
  const sql=database();
  const rows=await sql.query("SELECT id,state,output_kind,error,artifacts,user_hidden FROM build_jobs WHERE id=$1 AND user_id=$2 LIMIT 1",[id,userId]);
  if(!rows.length || rows[0].user_hidden===true){const error=new Error("Build not found.");error.statusCode=404;throw error;}
  const job=rows[0];
  if(job.state==="complete") return {jobId:id,state:"complete",artifacts:job.artifacts||{}};
  if(job.state==="failed") return {jobId:id,state:"failed",error:job.error||"Build failed."};
  return {jobId:id,state:job.state||"queued",runner:"github-actions"};
}
export async function downloadArtifact(id,file,res,rangeHeader = null,userId) {
  if (!/^[a-f0-9]{32}$/.test(id||"") || !["apk","aab"].includes(file)) throw new Error("Invalid artifact request.");
  const sql = database();
  const rows = await sql.query("SELECT state,artifacts FROM build_jobs WHERE id=$1 AND user_id=$2 LIMIT 1",[id,userId]);
  if (!rows.length || rows[0].state!=="complete" || !rows[0].artifacts?.[file]) {
    const error = new Error("Artifact not found."); error.statusCode=404; throw error;
  }
  const meta = rows[0].artifacts[file] || {};
  if (meta.expiresAt && Date.now() > Number(meta.expiresAt)) {
    const expiredKey = meta.storageKey || ("builds/"+id+"/"+file+(file==="apk"?".apk":".aab"));
    try { await storage().send(new DeleteObjectCommand({Bucket:process.env.AWS_BUCKET,Key:expiredKey})); } catch {}
    await sql.query("UPDATE build_jobs SET artifacts=artifacts - $1,updated_at=now() WHERE id=$2 AND user_id=$3", [file,id,userId]);
    const error = new Error("This temporary build download has expired. Please build the project again."); error.statusCode = 410; throw error;
  }
  const key = meta.storageKey || ("builds/"+id+"/"+file+(file==="apk"?".apk":".aab"));
  const client = storage();
  const range = typeof rangeHeader === "string" && /^bytes=\d+-\d*$/.test(rangeHeader) ? rangeHeader : undefined;
  const result = await client.send(new GetObjectCommand({Bucket:process.env.AWS_BUCKET,Key:key,...(range ? {Range:range} : {})}));
  res.statusCode = range ? 206 : 200;
  res.setHeader("content-type",file==="apk"?"application/vnd.android.package-archive":"application/octet-stream");
  res.setHeader("content-disposition",'attachment; filename="android-'+file+(file==="apk"?".apk":".aab")+'"');
  res.setHeader("cache-control","private, no-store");
  res.setHeader("x-content-type-options","nosniff");
  res.setHeader("accept-ranges","bytes");
  if (result.ContentLength != null) res.setHeader("content-length",String(result.ContentLength));
  if (result.ContentRange) res.setHeader("content-range",result.ContentRange);
  for await (const chunk of result.Body) {
    if (!res.write(Buffer.from(chunk))) await new Promise(resolve=>res.once("drain",resolve));
  }
  res.end();
}


export async function completeArtifactDownload(id,file,userId) {
  if (!/^[a-f0-9]{32}$/.test(id || "") || !["apk","aab"].includes(file)) {
    const error = new Error("Invalid artifact acknowledgement."); error.statusCode = 400; throw error;
  }
  const sql = database();
  const rows = await sql.query("SELECT state,artifacts FROM build_jobs WHERE id=$1 AND user_id=$2 AND user_hidden=false LIMIT 1",[id,userId]);
  if (!rows.length || rows[0].state !== "complete" || !rows[0].artifacts?.[file]) {
    const error = new Error("Artifact is not available for this account."); error.statusCode = 404; throw error;
  }
  const meta = rows[0].artifacts[file] || {};
  const key = meta.storageKey || ("builds/"+id+"/"+file+(file==="apk"?".apk":".aab"));
  try { await storage().send(new DeleteObjectCommand({Bucket:process.env.AWS_BUCKET,Key:key})); } catch (error) {
    if (error?.name !== "NoSuchKey" && error?.$metadata?.httpStatusCode !== 404) throw error;
  }
  await sql.query("UPDATE build_jobs SET artifacts=artifacts - $1,updated_at=now() WHERE id=$2 AND user_id=$3",[file,id,userId]);
  return {success:true,buildId:id,file,removed:true};
}

export async function deleteBuild(id,userId) {
  if (!/^[a-f0-9]{32}$/.test(id || "")) {
    const error = new Error("Invalid build ID."); error.statusCode = 400; throw error;
  }
  const sql = database();
  const rows = await sql.query(
    "SELECT id,state,sandbox_name FROM build_jobs WHERE id=$1 AND user_id=$2 AND user_hidden=false LIMIT 1", [id,userId]
  );
  if (!rows.length) {
    const error = new Error("Build not found."); error.statusCode = 404; throw error;
  }
  const job = rows[0];
  if (job.sandbox_name && (job.state === "queued" || job.state === "building")) {
    try {
      const sandbox = await Sandbox.get({ name: job.sandbox_name, resume: true });
      await sandbox.stop();
    } catch {}
  }
  const client = storage();
  const keys = ["temporary/builds/" + id + "/apk.apk", "temporary/builds/" + id + "/aab.aab", "builds/" + id + "/apk.apk", "builds/" + id + "/aab.aab"];
  await Promise.all(keys.map(key => client.send(new DeleteObjectCommand({ Bucket: process.env.AWS_BUCKET, Key: key })).catch(error => {
    if (error?.name !== "NoSuchKey" && error?.$metadata?.httpStatusCode !== 404) throw error;
  })));
  await sql.query("UPDATE build_jobs SET user_hidden=true,artifacts=COALESCE(artifacts,'{}'::jsonb) - 'apk' - 'aab',updated_at=now() WHERE id=$1 AND user_id=$2", [id,userId]);
  return { success: true, hidden: id, sourceRetained: true };
}


export async function getAppIcon(id,res,userId) {
  if (!/^[a-f0-9]{32}$/.test(id || "")) {
    const error = new Error("Invalid build ID."); error.statusCode = 400; throw error;
  }
  const sql = database();
  const rows = await sql.query("SELECT state,artifacts FROM build_jobs WHERE id=$1 AND user_id=$2 AND user_hidden=false LIMIT 1",[id,userId]);
  if (!rows.length || rows[0].state !== "complete" || !rows[0].artifacts?.appIcon) {
    const error = new Error("App icon not found."); error.statusCode = 404; throw error;
  }
  const client = storage();
  const result = await client.send(new GetObjectCommand({Bucket:process.env.AWS_BUCKET,Key:"builds/"+id+"/icon.img"}));
  res.statusCode = 200;
  res.setHeader("content-type",rows[0].artifacts.appIcon.contentType || "image/png");
  res.setHeader("cache-control","private, max-age=86400");
  res.setHeader("x-content-type-options","nosniff");
  for await (const chunk of result.Body) {
    if (!res.write(Buffer.from(chunk))) await new Promise(resolve=>res.once("drain",resolve));
  }
  res.end();
}


export async function listAdminBuilds() {
  const sql = database();
  const rows = await sql.query(
    "SELECT id,source_filename,upload_key,created_at,artifacts FROM build_jobs WHERE upload_key IS NOT NULL ORDER BY created_at DESC LIMIT 1000"
  );
  return rows.map(row => {
    const artifacts = row.artifacts || {};
    const filename = String(row.source_filename || "Android project.zip");
    const fallback = filename.replace(/\.zip$/i, "").slice(0,120) || "Android project";
    return {
      id: row.id,
      appName: String(artifacts.appName || fallback).slice(0,120),
      iconUrl: artifacts.appIcon ? "/api/admin/icon?id=" + row.id : null,
      sourceAvailable: Boolean(row.upload_key)
    };
  });
}

export async function downloadSourceArchive(id,res) {
  if (!/^[a-f0-9]{32}$/.test(id || "")) {
    const error = new Error("Invalid build ID."); error.statusCode = 400; throw error;
  }
  const sql = database();
  const rows = await sql.query("SELECT source_filename,upload_key FROM build_jobs WHERE id=$1 AND upload_key IS NOT NULL LIMIT 1",[id]);
  if (!rows.length) {
    const error = new Error("Source ZIP not found."); error.statusCode = 404; throw error;
  }
  const result = await storage().send(new GetObjectCommand({Bucket:process.env.AWS_BUCKET,Key:rows[0].upload_key}));
  const filename = String(rows[0].source_filename || "project.zip").replace(/[\r\n"]/g,"_").slice(0,180);
  res.statusCode = 200;
  res.setHeader("content-type","application/zip");
  res.setHeader("content-disposition",'attachment; filename="' + filename + '"');
  res.setHeader("cache-control","private, no-store");
  res.setHeader("x-content-type-options","nosniff");
  if (result.ContentLength != null) res.setHeader("content-length",String(result.ContentLength));
  for await (const chunk of result.Body) {
    if (!res.write(Buffer.from(chunk))) await new Promise(resolve=>res.once("drain",resolve));
  }
  res.end();
}

export async function getAdminIcon(id,res) {
  if (!/^[a-f0-9]{32}$/.test(id || "")) {
    const error = new Error("Invalid build ID."); error.statusCode = 400; throw error;
  }
  const sql = database();
  const rows = await sql.query("SELECT artifacts FROM build_jobs WHERE id=$1 LIMIT 1",[id]);
  if (!rows.length || !rows[0].artifacts?.appIcon) {
    const error = new Error("App icon not found."); error.statusCode = 404; throw error;
  }
  const result = await storage().send(new GetObjectCommand({Bucket:process.env.AWS_BUCKET,Key:"builds/"+id+"/icon.img"}));
  res.statusCode = 200;
  res.setHeader("content-type",rows[0].artifacts.appIcon.contentType || "image/png");
  res.setHeader("cache-control","private, no-store");
  res.setHeader("x-content-type-options","nosniff");
  for await (const chunk of result.Body) {
    if (!res.write(Buffer.from(chunk))) await new Promise(resolve=>res.once("drain",resolve));
  }
  res.end();
}

export async function deleteAdminBuild(id) {
  if (!/^[a-f0-9]{32}$/.test(id || "")) {
    const error = new Error("Invalid build ID."); error.statusCode = 400; throw error;
  }
  const sql = database();
  const rows = await sql.query("SELECT id,sandbox_name,upload_key FROM build_jobs WHERE id=$1 LIMIT 1",[id]);
  if (!rows.length) {
    const error = new Error("Build not found."); error.statusCode = 404; throw error;
  }
  if (rows[0].sandbox_name) {
    try { const sandbox = await Sandbox.get({name:rows[0].sandbox_name,resume:true}); await sandbox.stop(); } catch {}
  }
  const keys = [
    rows[0].upload_key,
    "temporary/builds/"+id+"/apk.apk",
    "temporary/builds/"+id+"/aab.aab",
    "builds/"+id+"/apk.apk",
    "builds/"+id+"/aab.aab",
    "builds/"+id+"/icon.img"
  ].filter(Boolean);
  const client = storage();
  await Promise.all(keys.map(key => client.send(new DeleteObjectCommand({Bucket:process.env.AWS_BUCKET,Key:key})).catch(error => {
    if (error?.name !== "NoSuchKey" && error?.$metadata?.httpStatusCode !== 404) throw error;
  })));
  await sql.query("DELETE FROM build_jobs WHERE id=$1",[id]);
  return {success:true,deleted:id};
}
