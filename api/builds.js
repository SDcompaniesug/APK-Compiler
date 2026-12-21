import { neon } from "@neondatabase/serverless";
import { getBuild, deleteBuild, json } from "../lib/_shared.js";
import { requireAuth } from "../lib/_auth.js";

export default async function handler(req,res) {
  let user;
  try { user = await requireAuth(req); }
  catch (error) { return json(res,error.statusCode || 401,{error:error.message || "Authentication required."}); }

  // Legacy /api/cancel route is rewritten here.
  if (req.method === "POST" && req.query?.operation === "cancel") {
    try {
      const id = String(req.body?.id || "");
      if (!/^[a-f0-9]{32}$/.test(id)) return json(res,400,{error:"Invalid build ID."});
      if (!process.env.DATABASE_URL) throw new Error("Neon database is not configured.");
      const sql = neon(process.env.DATABASE_URL);
      const rows = await sql.query("SELECT id,state FROM build_jobs WHERE id=$1 AND user_id=$2 LIMIT 1",[id,user.id]);
      if (!rows.length) return json(res,404,{error:"Build not found."});
      const job = rows[0];
      if (job.state === "complete" || job.state === "failed") return json(res,409,{error:"This build has already finished.",state:job.state});
      if (job.state === "cancelled") return json(res,200,{success:true,state:"cancelled"});
      const updated = await sql.query("UPDATE build_jobs SET state='cancelled',error=NULL,updated_at=now() WHERE id=$1 AND user_id=$2 AND state IN ('queued','building') RETURNING id",[id,user.id]);
      if (!updated.length) {
        const latest = await sql.query("SELECT state FROM build_jobs WHERE id=$1 AND user_id=$2 LIMIT 1",[id,user.id]);
        return json(res,409,{error:"Build state changed before cancellation completed.",state:latest[0]?.state || "unknown"});
      }
      return json(res,200,{success:true,state:"cancelled",id});
    } catch (error) {
      return json(res,error.statusCode || 500,{error:error?.message || "Could not cancel build."});
    }
  }

  if (req.method === "DELETE") {
    try {
      const result = await deleteBuild(req.query?.id,user.id);
      return json(res,200,result);
    } catch (error) {
      return json(res,error.statusCode || 500,{error:error?.message || "Could not delete build."});
    }
  }
  if (req.method !== "GET") return json(res,405,{error:"Use GET, DELETE, or POST for cancellation."});

  // Legacy /api/status route is rewritten here; an id means single-build status.
  if (req.query?.single === "1" || req.query?.id) {
    try {
      const result = await getBuild(req.query?.id,user.id);
      return json(res,200,result);
    } catch (error) {
      return json(res,error.statusCode || 404,{error:error?.message || "Build not found."});
    }
  }

  try {
    if (!process.env.DATABASE_URL) throw new Error("Neon database is not configured.");
    const sql = neon(process.env.DATABASE_URL);
    const rows = await sql.query(
      "SELECT id,state,output_kind,error,artifacts,created_at,updated_at FROM build_jobs WHERE user_id=$1 AND user_hidden=false ORDER BY created_at DESC LIMIT 50", [user.id]
    );
    const builds = await Promise.all(rows.map(async row => {
      let current = row;
      if (row.state === "queued" || row.state === "building") {
        try { current = { ...row, ...(await getBuild(row.id,user.id)) }; }
        catch (error) { current = { ...row, state:"building" }; }
      }
      return {
        id: row.id,
        state: current.state || row.state,
        output_kind: row.output_kind,
        error: current.error || row.error || null,
        artifacts: current.artifacts || row.artifacts || {},
        created_at: row.created_at,
        updated_at: row.updated_at
      };
    }));
    return json(res,200,{builds});
  } catch (error) {
    return json(res,500,{error:error?.message || "Could not load build history."});
  }
}