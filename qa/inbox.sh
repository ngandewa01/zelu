# Made-up messages put in the test phone's own inbox. The phone drops them quietly from an app that isn't its message app, so the
# shell is let in first; where that is not enough they go straight into the phone's message store.
appops set com.android.shell WRITE_SMS allow; appops set --uid 0 WRITE_SMS allow 2>/dev/null; appops set --uid 2000 WRITE_SMS allow 2>/dev/null
content insert --uri content://sms/inbox --bind address:s:VA-UNIONB-S --bind body:s:'Your Loan A/c *0455 Credited for Rs\:31200.00 on 06-10-2026 11\:20\:30 by BRANCH Avl Bal Rs\:12855.00. -Union Bank of India' --bind date:l:1791265860000 --bind read:i:1
content insert --uri content://sms/inbox --bind address:s:AX-HDFCBK-S --bind body:s:'UPDATE\: INR 31,200.00 debited from HDFC Bank XX0001 on 06-OCT-26. Info\: ACH D- UNION BANK OF INDIA-0045510. Avl bal\:INR 84,120.00' --bind date:l:1791254100000 --bind read:i:1
content insert --uri content://sms/inbox --bind address:s:VA-UNIONB-S --bind body:s:'Your Loan A/c *0455 Credited for Rs\:31200.00 on 06-11-2026 11\:20\:30 by BRANCH Avl Bal Rs\:12855.00. -Union Bank of India' --bind date:l:1793944260000 --bind read:i:1
content insert --uri content://sms/inbox --bind address:s:AX-HDFCBK-S --bind body:s:'UPDATE\: INR 31,200.00 debited from HDFC Bank XX0001 on 06-NOV-26. Info\: ACH D- UNION BANK OF INDIA-0045511. Avl bal\:INR 84,120.00' --bind date:l:1793932500000 --bind read:i:1
content insert --uri content://sms/inbox --bind address:s:VA-UNIONB-S --bind body:s:'Your Loan A/c *0455 Credited for Rs\:31200.00 on 06-12-2026 11\:20\:30 by BRANCH Avl Bal Rs\:12855.00. -Union Bank of India' --bind date:l:1796536260000 --bind read:i:1
content insert --uri content://sms/inbox --bind address:s:AX-HDFCBK-S --bind body:s:'UPDATE\: INR 31,200.00 debited from HDFC Bank XX0001 on 06-DEC-26. Info\: ACH D- UNION BANK OF INDIA-0045512. Avl bal\:INR 84,120.00' --bind date:l:1796524500000 --bind read:i:1
content insert --uri content://sms/inbox --bind address:s:VA-UNIONB-S --bind body:s:'Your Loan A/c *0455 Debited for Rs\:23990.00 on 30-11-2026 23\:10\:11 by INT Avl Bal Rs\:12855.00 -Union Bank of India' --bind date:l:1796060460000 --bind read:i:1
content insert --uri content://sms/inbox --bind address:s:AX-HDFCBK-S --bind body:s:'Txn Rs.320.00 On HDFC Bank Card 4821 At freshmart@ptys by UPI 635212345678 On 18-12 Not You? Call 18000000000' --bind date:l:1797600720000 --bind read:i:1
content insert --uri content://sms/inbox --bind address:s:AX-HDFCBK-S --bind body:s:'Rs.450.00 without OTP/PIN HDFC Bank Card x4821 At BOOK CORNER On 18-12-2026. Not you? Call 18000000000' --bind date:l:1797604320000 --bind read:i:1
content insert --uri content://sms/inbox --bind address:s:AX-HDFCBK-S --bind body:s:'Sent Rs.180.00 From HDFC Bank A/C *0001 To WWW GREENSOCIETY COM On 19/12/26 Ref 636200000777 Not You? Call 18000000000' --bind date:l:1797651120000 --bind read:i:1
N=$(content query --uri content://sms/inbox --projection address | grep -c "^Row")
if [ "$N" -lt 10 ]; then echo "store $N"; for D in /data/user_de/0/com.android.providers.telephony/databases/mmssms.db /data/data/com.android.providers.telephony/databases/mmssms.db; do [ -f $D ] && break; done; sqlite3 $D <<'SQL'
insert into sms(thread_id,address,body,date,read,type) values(1,'VA-UNIONB-S','Your Loan A/c *0455 Credited for Rs:31200.00 on 06-10-2026 11:20:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India',1791265860000,1,1);
insert into sms(thread_id,address,body,date,read,type) values(1,'AX-HDFCBK-S','UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on 06-OCT-26. Info: ACH D- UNION BANK OF INDIA-0045510. Avl bal:INR 84,120.00',1791254100000,1,1);
insert into sms(thread_id,address,body,date,read,type) values(1,'VA-UNIONB-S','Your Loan A/c *0455 Credited for Rs:31200.00 on 06-11-2026 11:20:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India',1793944260000,1,1);
insert into sms(thread_id,address,body,date,read,type) values(1,'AX-HDFCBK-S','UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on 06-NOV-26. Info: ACH D- UNION BANK OF INDIA-0045511. Avl bal:INR 84,120.00',1793932500000,1,1);
insert into sms(thread_id,address,body,date,read,type) values(1,'VA-UNIONB-S','Your Loan A/c *0455 Credited for Rs:31200.00 on 06-12-2026 11:20:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India',1796536260000,1,1);
insert into sms(thread_id,address,body,date,read,type) values(1,'AX-HDFCBK-S','UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on 06-DEC-26. Info: ACH D- UNION BANK OF INDIA-0045512. Avl bal:INR 84,120.00',1796524500000,1,1);
insert into sms(thread_id,address,body,date,read,type) values(1,'VA-UNIONB-S','Your Loan A/c *0455 Debited for Rs:23990.00 on 30-11-2026 23:10:11 by INT Avl Bal Rs:12855.00 -Union Bank of India',1796060460000,1,1);
insert into sms(thread_id,address,body,date,read,type) values(1,'AX-HDFCBK-S','Txn Rs.320.00 On HDFC Bank Card 4821 At freshmart@ptys by UPI 635212345678 On 18-12 Not You? Call 18000000000',1797600720000,1,1);
insert into sms(thread_id,address,body,date,read,type) values(1,'AX-HDFCBK-S','Rs.450.00 without OTP/PIN HDFC Bank Card x4821 At BOOK CORNER On 18-12-2026. Not you? Call 18000000000',1797604320000,1,1);
insert into sms(thread_id,address,body,date,read,type) values(1,'AX-HDFCBK-S','Sent Rs.180.00 From HDFC Bank A/C *0001 To WWW GREENSOCIETY COM On 19/12/26 Ref 636200000777 Not You? Call 18000000000',1797651120000,1,1);
SQL
fi
echo "INBOX $(content query --uri content://sms/inbox --projection address | grep -c "^Row")"
