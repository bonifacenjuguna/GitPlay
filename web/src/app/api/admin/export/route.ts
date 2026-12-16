import { accountsToCsv } from "@/lib/accounts";
import { currentAdmin } from "@/lib/admin";
import { fail } from "@/lib/http";
import { allAccounts, logAdmin } from "@/lib/users-db";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET() {
  const admin = await currentAdmin();
  if (!admin) return fail(401, "unauthorized");
  try {
    const rows = await allAccounts();
    await logAdmin(admin.login, `exported ${rows.length} account(s) to CSV`);
    return new Response(accountsToCsv(rows), {
      headers: {
        "Content-Type": "text/csv; charset=utf-8",
        "Content-Disposition": `attachment; filename="gitplay-accounts-${new Date().toISOString().slice(0, 10)}.csv"`,
        "Cache-Control": "no-store",
      },
    });
  } catch {
    return fail(503, "unavailable");
  }
}
