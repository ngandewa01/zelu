# Made-up bank messages as shell lines that put them in the test phone's inbox. Every name and number is invented.
import datetime,random,shlex
r=random.Random(5);now=datetime.datetime(2026,12,20,14,0);IST=datetime.timedelta(hours=5,minutes=30);ref=700000000000
S=[("SWIGGY",180,640),("BLINKIT",150,690),("UBER INDIA",120,420),("BIGBASKET",600,2400),("APOLLO PHARMACY",180,950),("SHREE GANESH STORES",40,400),("MSEDCL",1440,2100)]
def put(who,body,t):
    ms=int(((t-IST)-datetime.datetime(1970,1,1)).total_seconds()*1000);print("content insert --uri content://sms/inbox --bind address:s:%s --bind body:s:%s --bind date:l:%d --bind read:i:1"%(who,shlex.quote(body),ms))
for d in range(0,75):
    for _ in range(r.randint(1,2)):
        n,a,b=r.choice(S);t=now-datetime.timedelta(days=d,minutes=r.randint(5,500));ref+=1
        put("AX-HDFCBK-S","Sent Rs.%d.00 From HDFC Bank A/C *8352 To %s On %s Ref %d Not You? Call 18000000000/SMS BLOCK UPI to 7300000000"%(r.randint(a,b),n,t.strftime("%d/%m/%y"),ref),t)
for m in (10,11,12):
    t=datetime.datetime(2026,m,1,10,5);put("AX-HDFCBK-S","Update! INR 1,25,000.00 deposited in HDFC Bank A/c XX8352 on %s for NEFT Cr-CITI0000002-ACME TECHNOLOGIES PVT LTD-SALARY.Avl bal INR 1,48,210.00. Cheque deposits in A/C are subject to clearing"%t.strftime("%d-%b-%y").upper(),t)
