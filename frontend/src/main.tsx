import { useState, useEffect, FormEvent } from "react";
import { createRoot } from "react-dom/client";
import {
  Landmark,
  Wallet,
  ArrowRightLeft,
  CreditCard,
  ChartColumn,
  LifeBuoy,
  ShieldCheck,
  LogOut,
  Bell,
  User,
  House,
  CalendarDays,
} from "lucide-react";
import "./style.css";
type Row = Record<string, any>;
const headers = { "X-FinVault": "1", "Content-Type": "application/json" };
async function api(path: string, data?: Row) {
  const res = await fetch("/api/" + path, {
    headers,
    ...(data ? { method: "POST", body: JSON.stringify(data) } : {}),
  });
  const body = await res.json().catch(() => ({}));
  if (!res.ok)
    throw Error(
      res.status === 401
        ? "Signed out"
        : body.error || "Unable to process request",
    );
  return body;
}
const money = (n: number) =>
  new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR" }).format(
    n,
  );
const pages: Record<string, typeof House> = {
  Overview: House,
  Accounts: Wallet,
  Payments: ArrowRightLeft,
  Plans: CalendarDays,
  Cards: CreditCard,
  Insights: ChartColumn,
  Notifications: Bell,
  Profile: User,
  Support: LifeBuoy,
  Operations: ShieldCheck,
};
function App() {
  const [d, set] = useState<Row>(),
    [page, go] = useState("Overview"),
    [mode, auth] = useState("login"),
    [msg, tell] = useState(""),
    [busy, lock] = useState(false),
    [filter, search] = useState(""),
    [schedule, show] = useState<Row[]>([]);
  async function refresh() {
    try {
      set(await api("home"));
    } catch (e: any) {
      if (e.message === "Signed out") set(undefined);
      else tell(e.message);
    }
  }
  useEffect(() => {
    refresh();
    let timer = setInterval(refresh, 15000);
    return () => clearInterval(timer);
  }, []);
  async function run(action: string, data: Row = {}, form?: HTMLFormElement) {
    if (busy) return;
    if (
      [
        "Transfer",
        "External",
        "Bill",
        "Withdraw",
        "Close",
        "Remove",
        "Reverse",
        "Payoff",
        "Repay",
        "Accept",
        "Fixed",
      ].includes(action) &&
      !confirm(
        action +
          " " +
          (data.amount ? money(+data.amount) : "") +
          " " +
          (data.target || data.account || data.id || "") +
          "?",
      )
    )
      return;
    lock(true);
    tell("");
    try {
      if (action === "Estimate") {
        show(
          await api(
            "schedule?amount=" + data.amount + "&months=" + data.months,
          ),
        );
        return;
      }
      await api(action, { ...data, key: crypto.randomUUID() });
      if (action === "auth/logout") {
        set(undefined);
        go("Overview");
        auth("login");
        show([]);
        return;
      }
      if (["auth/register", "auth/resend", "auth/forgot"].includes(action)) {
        auth(action === "auth/forgot" ? "reset" : "verify");
        tell("Check Mailpit for your single-use code.");
      } else {
        tell(action === "auth/login" ? "" : "Saved successfully");
        auth("login");
      }
      form?.reset();
      await refresh();
    } catch (e: any) {
      tell(e.message);
    } finally {
      lock(false);
    }
  }
  function submit(action: string) {
    return (e: FormEvent<HTMLFormElement>) => {
      e.preventDefault();
      const form = e.currentTarget;
      run(action, Object.fromEntries(new FormData(form)), form);
    };
  }
  const brand = (
    <h2>
      <Landmark /> FinVault
    </h2>
  );
  const message = msg && (
    <button className="toast" onClick={() => tell("")}>
      {msg} ×
    </button>
  );
  if (!d)
    return (
      <main className="entry">
        {message}
        <section>
          {brand}
          <small>PERSONAL BANKING · SIMULATION</small>
          <h1>
            {mode === "login"
              ? "Welcome back"
              : mode === "register"
                ? "Create your account"
                : mode + " account"}
          </h1>
          <form key={mode} onSubmit={submit("auth/" + mode)}>
            {mode === "register" && (
              <input required name="name" placeholder="Full name" />
            )}
            <input
              required
              type="email"
              name="email"
              placeholder="Email address"
            />
            {["reset", "verify"].includes(mode) && (
              <input name="code" required placeholder="Code from Mailpit" />
            )}
            {["login", "register", "reset", "verify"].includes(mode) && (
              <input
                required
                name="password"
                type="password"
                placeholder="Password · 10+ characters, letters & numbers"
              />
            )}
            <button disabled={busy}>{mode}</button>
          </form>
          {["login", "register", "forgot", "resend"]
            .filter((m) => m !== mode)
            .map((m) => (
              <button key={m} className="link" onClick={() => auth(m)}>
                {m === "forgot"
                  ? "Forgot password"
                  : m === "resend"
                    ? "Resend code"
                    : m}
              </button>
            ))}
          <p>Virtual INR only. Use fictional details.</p>
        </section>
      </main>
    );
  const accounts: Row[] = d.accounts,
    items: Row[] = d.items,
    history: Row[] = d.history;
  const owns = (id: string) => accounts.some((a) => a.id === id);
  const total = accounts.reduce((n, a) => n + a.balance - a.held, 0);
  const completed = history.filter((h) =>
    ["COMPLETED", "REVERSED"].includes(h.status),
  );
  const sum = (rows: Row[]) => rows.reduce((n, r) => n + Number(r.amount), 0);
  const incoming = sum(completed.filter((h) => !owns(h.src))),
    outgoing = sum(completed.filter((h) => !owns(h.dst)));
  function field(spec: string) {
    const [name, label, ...opts] = spec.split("|");
    const options = name === "account" ? accounts.map((a) => a.id) : opts;
    return (
      <label key={name}>
        {label || name}
        {options.length || name === "account" ? (
          <select required name={name}>
            <option value="">Choose…</option>
            {options.map((x) => (
              <option key={x}>{x}</option>
            ))}
          </select>
        ) : (
          <input
            required
            name={name}
            list={name === "target" ? "payees" : undefined}
            type={
              name === "amount" || name === "months"
                ? "number"
                : name === "due"
                  ? "date"
                  : "text"
            }
            step={name === "amount" ? ".01" : undefined}
          />
        )}
      </label>
    );
  }
  function form(action: string, ...fields: string[]) {
    return (
      <section key={action}>
        <h3>{action}</h3>
        <form onSubmit={submit(action)}>
          {fields.map(field)}
          <button disabled={busy}>{action}</button>
        </form>
      </section>
    );
  }
  const button = (action: string, r: Row) => (
    <button
      disabled={busy}
      key={action}
      onClick={() => {
        const note = [
          "Approve",
          "Reject",
          "Accept",
          "Deny",
          "Verify",
          "Decline",
        ].includes(action)
          ? prompt("Decision notes")
          : undefined;
        if (note === null) return;
        run(action, {
          id: String(r.id || r.email),
          target: r.email,
          account: r.id,
          note,
        });
      }}
    >
      {action}
    </button>
  );
  function table(
    title: string,
    rows: Row[],
    cols: string,
    actions?: (r: Row) => any,
  ) {
    const keys = cols.split(" ");
    return (
      <section className="wide">
        <h3>{title}</h3>
        {!rows.length ? (
          <p>No records yet</p>
        ) : (
          <div className="scroll">
            <table>
              <thead>
                <tr>
                  {keys.map((k) => (
                    <th key={k}>{k}</th>
                  ))}
                  {actions && <th>Actions</th>}
                </tr>
              </thead>
              <tbody>
                {rows.map((r, i) => (
                  <tr key={i}>
                    {keys.map((k) => (
                      <td key={k}>
                        {k === "created"
                          ? new Date(r[k]).toLocaleString()
                          : [
                                "amount",
                                "balance",
                                "held",
                                "ledger",
                                "payment",
                                "remaining",
                                "interest",
                              ].includes(k) && r[k] != null
                            ? money(r[k])
                            : r[k]}
                      </td>
                    ))}
                    {actions && <td>{actions(r)}</td>}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    );
  }
  const historyTable = table(
    "Activity",
    history.filter((r) =>
      JSON.stringify(r).toLowerCase().includes(filter.toLowerCase()),
    ),
    "created kind amount src dst status memo id",
  );
  async function download(a: string, f: string) {
    const res = await fetch("/api/statement/" + f + "?account=" + a, {
      headers,
    });
    if (!res.ok) {
      tell("Download failed");
      return;
    }
    const link = document.createElement("a");
    link.href = URL.createObjectURL(await res.blob());
    link.download = a + "." + f;
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 5000);
  }
  const products = (...types: string[]) =>
    table(
      "Your records",
      items.filter((r) => types.includes(r.kind)),
      "id kind label account target amount months due state note",
      (r) =>
        ["Active", "Frozen"].includes(r.state)
          ? (r.kind === "Loan"
              ? ["Repay", "Payoff"]
              : r.kind === "Fixed"
                ? []
                : r.kind === "Card"
                  ? ["Toggle", "Remove"]
                  : ["Remove"]
            ).map((x) => button(x, r))
          : null,
    );
  return (
    <div className="app">
      {message}
      <aside>
        {brand}
        {Object.entries(pages).map(([p, Icon]) =>
          p === "Operations" && !d.bank && !d.queue && !d.holds ? null : (
            <button
              className={page === p ? "selected" : ""}
              key={p}
              onClick={() => {
                go(p);
                tell("");
              }}
            >
              <Icon size={18} />
              {p}
              {(p === "Notifications" &&
                d.alerts.filter((r: Row) => !r.seen).length) ||
                ""}
            </button>
          ),
        )}
        <button onClick={() => run("auth/logout")}>
          <LogOut size={18} />
          Sign out
        </button>
      </aside>
      <main>
        <header>
          <div>
            <small>FINVAULT / VIRTUAL INR</small>
            <h1>{page}</h1>
          </div>
          <b>{d.me.name}</b>
        </header>
        <div className="grid" key={page}>
          <datalist id="payees">
            {items
              .filter((i) => i.kind === "Beneficiary" && i.state === "Active")
              .map((i) => (
                <option value={i.target} key={i.id}>
                  {i.label}
                </option>
              ))}
          </datalist>
          {["Overview", "Insights"].includes(page) && (
            <>
              <section className="hero">
                <small>AVAILABLE BALANCE</small>
                <h1>{money(total)}</h1>
                <button onClick={() => go("Payments")}>
                  Send money →
                </button>{" "}
                <button onClick={() => go("Accounts")}>Manage accounts</button>
              </section>
              <section>
                <h3>Cash flow · all time</h3>
                {[
                  ["Incoming", incoming],
                  ["Outgoing", outgoing],
                ].map(([k, v]) => (
                  <div key={k}>
                    {k} · {money(+v)}
                    <progress value={v} max={Math.max(incoming, outgoing, 1)} />
                  </div>
                ))}
              </section>
            </>
          )}
          {page === "Overview" && (
            <>
              {!accounts.length &&
                form(
                  "Open",
                  "label|Nickname",
                  "target|Account type|Savings|Current|Student",
                )}
              <input
                className="wide"
                placeholder="Search transactions"
                value={filter}
                onChange={(e) => search(e.target.value)}
              />
              {historyTable}
            </>
          )}
          {page === "Accounts" && (
            <>
              {table(
                "Your accounts",
                accounts,
                "nickname kind id balance held status",
                (r) => (
                  <>
                    {button(r.status === "ACTIVE" ? "Freeze" : "Activate", r)}
                    {button("Close", r)}
                    {["pdf", "csv"].map((f) => (
                      <button key={f} onClick={() => download(r.id, f)}>
                        {f}
                      </button>
                    ))}
                  </>
                ),
              )}
              {form(
                "Open",
                "label|Nickname",
                "target|Account type|Savings|Current|Student",
              )}
              {form("Deposit", "account", "amount")}
              {form("Withdraw", "account", "amount")}
            </>
          )}
          {page === "Payments" && (
            <>
              {form(
                "Transfer",
                "account",
                "target|Recipient account",
                "amount",
                "label|Memo",
              )}
              {form("Beneficiary", "target|Recipient account", "label|Name")}
              {form(
                "Scheduled",
                "months|Number of monthly transfers",
                "account",
                "target|Recipient account",
                "amount",
                "due",
                "label|Memo",
              )}
              {form("Bill", "account", "amount", "label|Biller")}
              {form(
                "External",
                "account",
                "amount",
                "label|Fictional recipient",
              )}
              {products("Beneficiary", "Scheduled")}
            </>
          )}
          {page === "Plans" && (
            <>
              {form(
                "Loan",
                "account",
                "label|Product · 12% APR|Personal|Home|Education|Business|Vehicle",
                "amount",
                "months",
                "note|Monthly income and expenses",
              )}
              {form(
                "Fixed",
                "account",
                "label|Name · 6% simple annual interest",
                "amount",
                "months",
              )}
              {form("Estimate", "amount", "months")}
              {schedule.length > 0 &&
                table(
                  "Loan schedule · 12% APR",
                  schedule,
                  "month payment interest remaining",
                )}
              {products("Loan", "Fixed")}
            </>
          )}
          {page === "Cards" && (
            <>
              {form(
                "Card",
                "account",
                "label|Virtual card|Debit|Credit",
                "amount|Spending limit",
              )}
              {items
                .filter((i) => i.kind === "Card")
                .map((i) => (
                  <section key={i.id} className="hero">
                    <small>FINVAULT • {i.label}</small>
                    <h2>FV •••• {String(i.id).padStart(4, "0")}</h2>
                    {d.me.name} · {i.due} · {i.state}
                  </section>
                ))}
              {products("Card")}
            </>
          )}
          {page === "Insights" && (
            <>
              {form("Budget", "label|Budget name", "amount")}
              {form("Goal", "label|Savings goal", "amount")}
              {items
                .filter(
                  (i) =>
                    ["Budget", "Goal"].includes(i.kind) && i.state === "Active",
                )
                .map((i) => (
                  <section key={i.id}>
                    {i.label} · {money(i.amount)}
                    <progress
                      value={i.kind === "Goal" ? total : outgoing}
                      max={i.amount}
                    />
                    {i.kind === "Budget" &&
                      outgoing > i.amount &&
                      "Over budget"}
                  </section>
                ))}
              {products("Budget", "Goal")}
            </>
          )}
          {page === "Profile" && (
            <>
              <section>
                {d.me.email}
                <p>
                  {d.me.phone} {d.me.address}
                </p>
                KYC · {d.me.kyc}
              </section>
              {form(
                "Profile",
                "label|Display name",
                "target|Phone",
                "note|Address",
              )}
              {form(
                "Verification",
                "label|Simulated KYC · fictional identity only",
              )}
            </>
          )}
          {page === "Notifications" && (
            <>
              {button("Read", { id: "all" })}
              {table("Notifications", d.alerts, "created body", (r) =>
                r.seen ? "Read" : "New",
              )}
            </>
          )}
          {page === "Support" && (
            <>
              {form("Support", "label|Message")}
              {table(
                "Tickets",
                items.filter((i) => i.kind === "Support"),
                "label state note",
              )}
            </>
          )}
          {page === "Operations" && (
            <>
              {d.holds &&
                table("Fraud review", d.holds, "src dst amount risk", (r) =>
                  ["Approve", "Reject"].map((x) => button(x, r)),
                )}
              {d.queue &&
                table(
                  "Applications & tickets",
                  d.queue,
                  "owner kind label amount months note",
                  (r) => ["Accept", "Deny"].map((x) => button(x, r)),
                )}
              {d.members &&
                table(
                  "Customers",
                  d.members,
                  "name email role identity_note kyc",
                  (r) =>
                    r.kyc === "PENDING" &&
                    ["Verify", "Decline"].map((x) => button(x, r)),
                )}
              {d.me.role === "SUPER_ADMIN" &&
                form(
                  "Role",
                  "target|Member email",
                  "label|Role|CUSTOMER|BANK_EMPLOYEE|FRAUD_ANALYST|ADMIN",
                )}
              {d.bank && (
                <>
                  {table(
                    "Ledger reconciliation",
                    d.bank,
                    "owner id balance ledger held status",
                    (r) =>
                      r.owner &&
                      button(r.status === "ACTIVE" ? "Freeze" : "Activate", r),
                  )}
                  {table(
                    "Journal",
                    d.journal,
                    "created kind amount src dst status",
                    (r) =>
                      r.status === "COMPLETED" &&
                      [
                        "Transfer",
                        "Bill",
                        "External",
                        "Deposit",
                        "Withdraw",
                      ].includes(r.kind) &&
                      button("Reverse", r),
                  )}
                  {table("Audit", d.audit, "created actor event")}
                </>
              )}
            </>
          )}
        </div>
      </main>
    </div>
  );
}
createRoot(document.getElementById("root")!).render(<App />);
