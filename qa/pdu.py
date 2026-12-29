#!/usr/bin/env python3
# Makes the raw form of a text message from a bank-style sender name: pdu.py SENDER "text"
import sys,datetime
G="@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\x1bÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
def pack(t):
    n=0; b=0; o=[]
    for c in t:
        b|=G.index(c)<<n; n+=7
        while n>=8: o.append(b&255); b>>=8; n-=8
    if n: o.append(b&255)
    return bytes(o)
s,t=sys.argv[1],sys.argv[2].replace('\\n','\n')[:160]
a=pack(s); semi=(len(s)*7+3)//4
d=datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=5,minutes=30)))
if len(sys.argv)>3: d=datetime.datetime.strptime(sys.argv[3],'%Y%m%d%H%M%S')
sw=lambda v:(v%10)<<4|v//10
ts=bytes([sw(d.year%100),sw(d.month),sw(d.day),sw(d.hour),sw(d.minute),sw(d.second),sw(22)])
p=bytes([0,4,semi,0xD0])+a+bytes([0,0x11])+ts+bytes([len(t)])+pack(t)
print(p.hex().upper())
