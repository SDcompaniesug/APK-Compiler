import { neon } from "@neondatabase/serverless";
import { S3Client, GetObjectCommand, PutObjectCommand } from "@aws-sdk/client-s3";
import { getSignedUrl } from "@aws-sdk/s3-request-presigner";
import { json } from "../lib/_shared.js";
const allowed=["apk","aab","both","release-apk","release-aab","release-both"];

export default async function handler(req,res){
 if(!process.env.RUNNER_SHARED_SECRET || req.headers.authorization!=="Bearer "+process.env.RUNNER_SHARED_SECRET) return json(res,401,{error:"Unauthorized."});
 try{
  const sql=neon(process.env.DATABASE_URL);
  // Runner result POST is handled by this same function to stay within Hobby limits.
  if(req.method==="POST"){
   const body=req.body||{},id=String(body.jobId||"");
   if(!/^[a-f0-9]{32}$/.test(id)) return json(res,400,{error:"Invalid job ID."});
   if(body.state==="failed"){
    const error=String(body.error||"GitHub Actions build failed.").slice(0,12000);
    await sql.query("UPDATE build_jobs SET state='failed',error=$1,updated_at=now() WHERE id=$2 AND state IN ('queued','building')",[error,id]);
    return json(res,200,{success:true,state:"failed"});
   }
   if(body.state!=="complete" || !body.artifacts || typeof body.artifacts!=="object") return json(res,400,{error:"Invalid runner result."});
   const artifacts={};
   for(const kind of ["apk","aab"]){
    const item=body.artifacts[kind];
    if(!item) continue;
    const size=Number(item.size);
    if(!Number.isSafeInteger(size)||size<=0||size>500*1024*1024) return json(res,400,{error:"Invalid artifact size."});
    artifacts[kind]={size,url:"/api/download?id="+id+"&file="+kind,storageKey:"temporary/builds/"+id+"/"+kind+(kind==="apk"?".apk":".aab"),expiresAt:Date.now()+7*24*60*60*1000};
   }
   if(!Object.keys(artifacts).length) throw new Error("No build artifacts were reported.");
   if(body.appName) artifacts.appName=String(body.appName).slice(0,120);
   const updated=await sql.query("UPDATE build_jobs SET state='complete',artifacts=$1::jsonb,error=NULL,updated_at=now() WHERE id=$2 AND state IN ('queued','building') RETURNING id",[JSON.stringify(artifacts),id]);
   if(!updated.length) return json(res,409,{error:"Build is no longer active."});
   return json(res,200,{success:true,state:"complete",artifacts});
  }
  if(req.method!=="GET") return json(res,405,{error:"Use GET or POST."});
  const id=String(req.query?.id||"");
  if(!/^[a-f0-9]{32}$/.test(id)) return json(res,400,{error:"Invalid job ID."});
  const rows=await sql.query("SELECT id,state,output_kind,upload_key FROM build_jobs WHERE id=$1 LIMIT 1",[id]);
  if(!rows.length || !rows[0].upload_key) return json(res,404,{error:"Build job not found."});
  if(!["queued","building"].includes(rows[0].state)) return json(res,409,{error:"Build is no longer active."});
  await sql.query("UPDATE build_jobs SET state='building',updated_at=now() WHERE id=$1 AND state='queued'",[id]);
  if(!allowed.includes(rows[0].output_kind)) return json(res,400,{error:"Invalid output format."});
  const client=new S3Client({region:process.env.AWS_REGION,endpoint:process.env.AWS_ENDPOINT_URL_S3,forcePathStyle:true,credentials:{accessKeyId:process.env.AWS_ACCESS_KEY_ID,secretAccessKey:process.env.AWS_SECRET_ACCESS_KEY}});
  const bucket=process.env.AWS_BUCKET;
  const sourceUrl=await getSignedUrl(client,new GetObjectCommand({Bucket:bucket,Key:rows[0].upload_key}),{expiresIn:3600});
  const result={jobId:id,output:rows[0].output_kind,sourceUrl,uploadUrls:{}};
  for(const kind of ["apk","aab"]){
   if(rows[0].output_kind!=="both" && rows[0].output_kind!=="release-both" && rows[0].output_kind!==kind && rows[0].output_kind!==("release-"+kind)) continue;
   const key="temporary/builds/"+id+"/"+kind+(kind==="apk"?".apk":".aab");
   result.uploadUrls[kind]=await getSignedUrl(client,new PutObjectCommand({Bucket:bucket,Key:key,ContentType:kind==="apk"?"application/vnd.android.package-archive":"application/octet-stream"}),{expiresIn:21600});
  }
  return json(res,200,result);
 }catch(e){return json(res,500,{error:e?.message||"Runner request failed."});}
}