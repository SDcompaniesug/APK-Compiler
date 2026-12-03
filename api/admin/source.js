import { downloadSourceArchive, json } from "../../lib/_shared.js";
import { requireAdmin } from "../../lib/_auth.js";

export default async function handler(req,res) {
  if (req.method !== "GET") return json(res,405,{error:"Use GET."});
  try {
    await requireAdmin(req);
    await downloadSourceArchive(String(req.query?.id || ""),res);
  } catch (error) {
    if (!res.headersSent) return json(res,error.statusCode || 500,{error:error?.message || "Source download failed."});
    res.destroy(error);
  }
}