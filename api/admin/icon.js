import { getAdminIcon, json } from "../../lib/_shared.js";
import { requireAdmin } from "../../lib/_auth.js";

export default async function handler(req,res) {
  if (req.method !== "GET") return json(res,405,{error:"Use GET."});
  try {
    await requireAdmin(req);
    await getAdminIcon(String(req.query?.id || ""),res);
  } catch (error) {
    if (!res.headersSent) return json(res,error.statusCode || 500,{error:error?.message || "Could not load app icon."});
    res.destroy(error);
  }
}