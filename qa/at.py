import sys,re,html
w=re.compile("^("+sys.argv[1]+")$",re.I);x=sys.stdin.read()
for m in re.finditer(r"<node [^>]*>",x):
    n=m[0];t=[html.unescape(re.search(k+'="([^"]*)"',n)[1]) for k in ("text","content-desc")]
    if any(w.match(v) for v in t if v):
        a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups()));print((a[0]+a[2])//2,(a[1]+a[3])//2);break
