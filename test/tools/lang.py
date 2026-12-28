"""Texts and dictionaries. Without arguments: checks that every dictionary has every text, and says how many texts do not go through one yet.
  python3 test/tools/lang.py            check
  python3 test/tools/lang.py en         list what en.json lacks, as JSON to be filled in
"""
import re,sys,glob,json,os
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)),"../.."))
CYR=re.compile("[а-яёА-ЯЁ]"); ALIEN=("highlight","xterm","addon","dict.js","lang.js")
JS={f:open(f,encoding="utf-8").read() for f in sorted(glob.glob("assets/*.js")) if not any(a in f for a in ALIEN)}; DIAG=("Peek","Rtsp","Voice","Heard","Links","Say") # they speak only in the report for the author
JAVA={f:open(f,encoding="utf-8").read() for f in sorted(glob.glob("src/ru/polka/nas/*.java")) if os.path.basename(f)[:-5] not in DIAG}
un=lambda s:re.sub(r"\\u([0-9a-fA-F]{4})",lambda m:chr(int(m[1],16)),s).replace("\\n","\n").replace("\\'","'").replace('\\"','"').replace("\\`","`").replace("\\\\","\\")
def tick(s,i):
    """The key of a template that begins at i, and where it ends: every ${…} is a place."""
    k="";n=0
    while s[i]!="`":
        if s[i]=="\\": k+=s[i:i+2]; i+=2
        elif s.startswith("${",i):
            d=1; i+=2
            while d:
                if s[i]=="`": _,i=tick(s,i+1)
                elif s[i] in "'\"":
                    q=s[i]; i+=1
                    while s[i]!=q: i+=2 if s[i]=="\\" else 1
                    i+=1
                else: d+=(s[i]=="{")-(s[i]=="}"); i+=1
            k+="{%d}"%n; n+=1
        else: k+=s[i]; i+=1
    return k,i+1
def skip(s,i):
    """Past one argument of a call."""
    d=0
    while d or s[i] not in ",)":
        if s[i]=="`": _,i=tick(s,i+1); continue
        if s[i] in "'\"":
            q=s[i]; i+=1
            while s[i]!=q: i+=2 if s[i]=="\\" else 1
        elif s[i] in "([{": d+=1
        elif s[i] in ")]}": d-=1
        i+=1
    return i
def keys():
    """text -> where it is used; what is between two ends in the source is taken out, the rest is what no dictionary sees"""
    out={}; left=0
    for f,s in JS.items():
        cut=[]
        for m in re.finditer(r"(?<![\w$.])(_t|_h)`",s):
            k,e=tick(s,m.end()); out.setdefault(un(k),set()).add(f); cut.append((m.start(),e))
        for m in re.finditer(r"(?<![\w$.])(?:_t|_h)\('((?:[^'\\]|\\.)*)'",s): out.setdefault(un(m[1]),set()).add(f); cut.append(m.span())
        for m in re.finditer(r"(?<![\w$.])_c\('([^']*)', '((?:[^'\\]|\\.)*)'",s): out.setdefault(un(m[2])+"@@"+m[1],set()).add(f); cut.append(m.span())
        for m in re.finditer(r"(?<![\w$.])_n\(",s):
            i=skip(s,m.end()); w=re.compile(r", '((?:[^'\\]|\\.)*)'").match(s,i)
            if w: out.setdefault(un(w[1]),set()).add(f); cut.append((w.start(),w.end()))
        t=list(s)
        for a,b in cut:
            if s[a:b].startswith(("_t`","_h`")): # the values between the words may hold texts of their own
                b=a+3; 
            t[a:b]=" "*(b-a)
        left+=sum(bool(CYR.search(x)) for x in re.findall(r"'((?:[^'\\\n]|\\.)*)'","".join(t)))
    for f,s in JAVA.items():
        S=r'"((?:[^"\\]|\\.)*)"'; t=s
        for p,w in ((r"\bSay\.t\("+S,0),(r"\bSay\.n\([^\"]*?, "+S,0),(r"\bSay\.c\("+S+", "+S,1)):
            for m in re.finditer(p,s): out.setdefault(un(m[2])+"@@"+un(m[1]) if w else un(m[1]),set()).add(f)
            t=re.sub(p,"",t)
        t=re.sub(r"(?m)^\s*/?\*.*$|//.*$|public String story\(\).*|Seeker\.note\([^;]*;|Pattern\.compile\([^;]*;","",t)
        left+=sum(bool(CYR.search(un(x))) for x in re.findall(S,t))
    return {k:v for k,v in out.items() if CYR.search(k) or "«" in k},left
FORMS=dict.fromkeys(('uk','be','sr','pl','cs','sk'),3)|dict.fromkeys(('zh','ja','ko','vi','id','th'),1)
def faults(d,ks,lang='en'):
    """what is wrong with a dictionary"""
    bad=[]; places=lambda s:sorted(set(re.findall(r"\{\d+\}",s)))
    for k in ks:
        v=d.get(k)
        if not v: bad.append("no translation: "+k); continue
        src=k.split("@@")[0]; forms=v.split("|")
        need=FORMS.get(lang,2)
        if "|" in src and len(forms)!=need: bad.append("%s forms are needed: %s"%({1:"one",2:"two",3:"three"}[need],k))
        elif "|" not in src and "|" in v: bad.append("forms where there are none: "+k)
        if places(src)!=places(v): bad.append("other places for the values: %s -> %s"%(k,v))
        if lang not in('uk','be','sr') and CYR.search(v): bad.append("still Russian: %s -> %s"%(k,v))
        if src[:1]==" " and v[:1]!=" " or src[-1:]==" " and v[-1:]!=" ": bad.append("a space is lost: "+k)
    return bad+["not used any more: "+k for k in d if k not in ks]
if __name__=="__main__":
    ks,left=keys(); ok=True
    if len(sys.argv)>1:
        p="assets/lang/%s.json"%sys.argv[1]; d=json.load(open(p,encoding="utf-8")) if os.path.exists(p) else {}; print(json.dumps({k:"" for k in sorted(ks) if not d.get(k)},ensure_ascii=False,indent=1)); sys.exit()
    for p in sorted(glob.glob("assets/lang/*.json")):
        b=faults(json.load(open(p,encoding="utf-8")),ks,os.path.basename(p)[:2]); ok=ok and not b; print("%s: %s"%(p,"%d faults"%len(b) if b else "whole, %d texts"%len(ks))); print("\n".join("  "+x for x in b[:40]))
    print("texts that go through a dictionary: %d, still written straight: %d"%(len(ks),left)); sys.exit(0 if ok else 1)
