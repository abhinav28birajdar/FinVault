"""Run only against an isolated test database, with port 1025 free."""
import requests, socketserver, threading, uuid, re
from decimal import Decimal

class Mail(socketserver.StreamRequestHandler):
    def handle(self):
        self.wfile.write(b"220 localhost\r\n")
        for line in self.rfile:
            reply = b"250 OK"
            if line.startswith(b"DATA"):
                self.wfile.write(b"354 Send\r\n")
                msg = b"".join(iter(self.rfile.readline,b".\r\n"))
                self.server.code = re.findall(rb"[a-f0-9-]{36}",msg)[-1].decode()
            if line.startswith(b"QUIT"):
                self.wfile.write(b"221 Bye\r\n")
                return
            self.wfile.write(reply+b"\r\n")

mail=socketserver.TCPServer(("127.0.0.1",1025),Mail)
threading.Thread(target=mail.serve_forever,daemon=True).start()
url="http://localhost:8080/api/"
def send(s,path,**data):
    r=s.post(url+path,json=dict(data,key=str(uuid.uuid4())),timeout=15)
    assert r.ok,(path,r.status_code,r.text)
    return r.json()
def home(s):
    return s.get(url+"home").json()
def register(name):
    s=requests.Session()
    s.headers["X-FinVault"]="1"
    data=dict(name=name,email=name+"@finvault.test",password="Test9"+uuid.uuid4().hex)
    send(s,"auth/register",**data)
    send(s,"auth/forgot",**data)
    action="reset" if name=="admin" and home_check_existing else "verify"
    send(s,"auth/"+action,code=mail.code,**data)
    send(s,"auth/login",**data)
    return s
import os
home_check_existing=bool(os.getenv("REUSE_TEST_ADMIN"))
s=register(uuid.uuid4().hex)
admin=register("admin")
for nickname in ["Main","Second"]:
    send(s,"Open",label=nickname,target="Savings")
a,b=[x["id"] for x in home(s)["accounts"]]
send(s,"Deposit",account=a,amount=70000)
send(s,"Withdraw",account=a,amount=500)
send(s,"Beneficiary",target=b,label="Other")
send(s,"Transfer",account=a,target=b,amount=500)
held=send(s,"Transfer",account=a,target=b,amount=50000)
assert held["status"]=="UNDER_REVIEW"
assert s.post(url+"Approve",json={"id":held["id"]}).status_code==400
send(admin,"Approve",id=held["id"],note="Checked")
send(s,"Loan",account=a,label="Education",amount=5000,months=12)
loan=str(home(s)["items"][0]["id"])
send(admin,"Accept",id=loan,note="Approved")
send(s,"Repay",id=loan)
send(s,"Payoff",id=loan)
send(s,"Card",account=a,label="Debit",amount=500)
card=str(home(s)["items"][0]["id"])
for state in ["Frozen","Active"]:
    send(s,"Toggle",id=card)
    assert home(s)["items"][0]["state"]==state
send(s,"Fixed",account=a,label="Reserve",amount=500,months=6)
for fmt,prefix in [("csv",b"Posted"),("pdf",b"%PDF")]:
    r=s.get(url+"statement/"+fmt,params=dict(account=a))
    assert r.content.startswith(prefix),(fmt,r.status_code)
assert all(Decimal(str(x["balance"]))==Decimal(str(x["ledger"])) for x in home(admin)["bank"])
assert home(s)["alerts"]
send(s,"auth/logout")
assert s.get(url+"home").status_code==401
print("API smoke passed")