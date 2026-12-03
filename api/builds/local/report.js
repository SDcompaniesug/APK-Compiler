import { neon } from "@neondatabase/serverless";
import { json } from "../../_shared.js";
import { requireAuth } from "../../_auth.js";

export default async function handler(req,res) {
  if (req.method !== "POST") return json(res,405,{error:"Use POST."});
  try {
    const user = await requireAuth(req);
    const id = String(req.body?.jobId || "");
    const state = String(req.body?.state || "");
    const errorText = String(req.body?.error || "").slice(0,4000);
    if (!/^[a-f0-9]{32}$/.test(id)) return json(res,400,{error:"Invalid build ID."});
    if (!["complete","failed"].includes(state)) return json(res,400,{error:"Invalid local build state."});
    const raw = Array.isArray(req.body?.artifacts) ? req.body.artifacts : [];
    const artifacts = {};
    for (const item of raw.slice(0,8)) {
      const name = String(item?.name || "");
      const size = Number(item?.size || 0);
      const type = String(item?.type || "").toLowerCase();
      if (!["apk","aab"].includes(type) || !Number.isSafeInteger(size) || size <= 0 || size > 2 * 1024 * 1024 * 1024) continue;
      if (!/^APKCompiler-[A-Za-z0-9_-]+\.(apk|aab)$/i.test(name) || !name.toLowerCase().endsWith("." + type)) continue;
      artifacts[type] = { name, size };
    }
    if (state === "complete" && Object.keys(artifacts).length === 0) return json(res,400,{error:"A successful build must report at least one APK/AAB artifact."});
    if (!process.env.DATABASE_URL) return json(res,503,{error:"Build management database is not configured."});
    const sql = neon(process.env.DATABASE_URL);
    const rows = await sql.query(
      "UPDATE public.build_jobs SET state=$1,artifacts=$2::jsonb,error=$3,sandbox_name='local-device-finished',updated_at=now(),expires_at=now()+interval '30 days' WHERE id=$4 AND user_id=$5 AND build_source='local' RETURNING id,state",
      [state,JSON.stringify(artifacts),state === "failed" ? (errorText || "Local compilation failed.") : null,id,user.id]
    );
    if (!rows.length) return json(res,404,{error:"Local build authorization was not found for this account."});
    return json(res,200,{success:true,jobId:id,state:rows[0].state,artifacts});
  } catch (error) {
    return json(res,error.statusCode || 500,{error:error?.message || "Could not report local build result."});
  }
}
