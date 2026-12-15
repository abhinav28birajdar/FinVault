-- Disposable local databases only. Sign in through Forgot password and Mailpit.
begin;
insert into member(email,hash,name,role,verified)
select lower(u)||'@finvault.test','disabled',u,r,true
from (values ('Admin','SUPER_ADMIN'),('Employee','BANK_EMPLOYEE'),('Analyst','FRAUD_ANALYST')) s(u,r)
on conflict do nothing;

do $$
declare
  i integer;
  j integer;
  u text;
  a text;
  b text;
  ref uuid;
  amt numeric;
  dt timestamptz;
  src_id text;
  dst_id text;
  activity text;
begin
for i in 1..20 loop
  u:='demo'||i||'@finvault.test';
  if exists(select 1 from member where email=u) then continue; end if;
  a:='FVDEMO'||i||'A';
  b:='FVDEMO'||i||'B';
  insert into member(email,hash,name,verified,kyc)
  values(u,'disabled',(array['Asha','Neel','Diya','Ravi','Leela'])[1+(i-1)%5]||' Demo '||i,true,'VERIFIED');
  insert into account(id,owner,kind,nickname) values(a,u,'Savings','Everyday'),(b,u,'Current','Travel');
  for j in 1..10 loop
    ref:=gen_random_uuid();
    dt:=now()-make_interval(days=>32-3*j);
    src_id:=case when j in (1,5,8) then 'SYSTEM' else a end;
    dst_id:=case when src_id='SYSTEM' then a when j in (3,9) then b else 'SYSTEM' end;
    activity:=case when src_id='SYSTEM' then 'Deposit' when dst_id=b then 'Transfer' when j=10 and i<=5 then 'Fixed' else 'Bill' end;
    amt:=case when j=1 then 75000+i*120 when j=10 and i<=5 then 5000 else 100*j+25*i end;
    insert into movement(id,actor,request,src,dst,amount,kind,memo,status,created,completed)
    values(ref,u,'demo-'||j,src_id,dst_id,amt,activity,(array['Opening balance','Utilities','Trip fund','Books','Income','Groceries','Internet','Bonus','Travel','Savings'])[j],'COMPLETED',dt,dt);
    insert into posting values(ref,src_id,-amt),(ref,dst_id,amt);
    update account set balance=balance-amt where id=src_id;
    update account set balance=balance+amt where id=dst_id;
  end loop;
  if i<=15 then
    insert into item(owner,kind,label,target,state) values(u,'Beneficiary','Travel fund',b,'Active');
  end if;
  if i<=10 then
    insert into item(owner,kind,label,account,amount,months,state,due) values
      (u,'Loan','Education',a,20000,12,'Pending',null),
      (u,'Card','Debit',a,8000,null,'Active',current_date+1095),
      (u,'Support','How do I download a statement?',null,null,null,'Pending',null);
    insert into movement(id,actor,request,src,dst,amount,kind,memo,status,risk)
      values(gen_random_uuid(),u,'demo-risk',a,b,50000,'Transfer','Travel','UNDER_REVIEW','80 • Large payment');
    update account set held=50000 where id=a;
  end if;
  if i<=5 then
    insert into item(owner,kind,label,account,amount,months,state,due)
    values(u,'Fixed','Reserve',a,5000,6,'Active',current_date+178);
  end if;
  insert into notice(owner,body) values(u,'Welcome to FinVault. All funds are virtual.');
end loop;
if exists(select 1 from reconciliation where balance<>ledger) then raise exception 'Reconciliation failed';end if;
end $$;
commit;