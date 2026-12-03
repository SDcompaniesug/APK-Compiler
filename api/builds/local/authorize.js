import { neon } from "@neondatabase/serverless";
import { json, newId } from "../../_shared.js";
import { requireAuth } from "../../_auth.js";

const OUTPUTS = new Set(["apk","aab","both","release-apk","release-aab","release-both"]);

export default async function handler(req,res) {
  if (req.method !== "POST") return json(res,405,{error:"Use POST."});
  try {
    const user = await requireAuth(req);
    const fileName = String(req.body?.fileName || "");
    const size = Number(req.body?.size || 0);
    const output = String(req.body?.output || "apk");
    if (!/\.zip$/i.test(fileName)) return json(res,400,{error:"Choose a .zip project file."});
    if (!Number.isSafeInteger(size) || size < 22 || size > 50 * 1024 * 1024) return json(res,413,{error:"Project ZIP must be between 22 bytes and 50 MB."});
    if (!OUTPUTS.has(output)) return json(res,400,{error:"Choose a supported build output."});
    if (!process.env.DATABASE_URL) return json(res,503,{error:"Build management database is not configured."});
    const sql = neon(process.env.DATABASE_URL);
    const policy = await sql.query(
      "SELECT status,daily_build_limit FROM public.app_users WHERE id=$1 LIMIT 1",
      [user.id]
    );
    if (!policy.length) return json(res,401,{error:"Account not found. Please sign in again."});
    const status = String(policy[0].status || "active").toLowerCase();
    if (status !== "active") return json(res,403,{error:status === "banned" ? "This account has been disabled." : "Your account is currently restricted. Contact support."});
    const limit = policy[0].daily_build_limit == null ? null : Number(policy[0].daily_build_limit);
    const id = newId();
    const rows = await sql.query(
      "WITH usage AS (SELECT COUNT(*)::int AS used FROM public.build_jobs WHERE user_id=$1 AND build_source='local' AND created_at >= date_trunc('day', now()) AND state <> 'cancelled'), inserted AS (INSERT INTO public.build_jobs (id,user_id,state,output_kind,sandbox_name,build_source,created_at,updated_at,expires_at) SELECT $2,$1,'building',$3,'local-device','local',now(),now(),now()+interval '7 days' FROM usage WHERE $4::integer IS NULL OR usage.used < $4::integer RETURNING id) SELECT inserted.id, usage.used, $4::integer AS daily_limit FROM usage LEFT JOIN inserted ON TRUE",
      [user.id,id,output,limit]
    );
    if (!rows.length || !rows[0].id) {
      const used = rows[0]?.used ?? 0;
      return json(res,429,{error:"Daily build limit reached ("+used+"/"+limit+"). Try again tomorrow or contact an administrator.",used,limit});
    }
    return json(res,201,{jobId:id,state:"building",source:"local",dailyUsed:Number(rows[0].used)+1,dailyLimit:limit});
  } catch (error) {
    return json(res,error.statusCode || 500,{error:error?.message || "Could not authorize local build."});
  }
}
