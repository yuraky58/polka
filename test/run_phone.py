"""The app itself on Android, against the pretend NAS of the other tests: does it start, sign in, draw, live through leaving and turning, and come back signed in.
Needs adb with one running emulator whose build is userdebug: there Android lets a WebView be looked into, which the app itself never allows. python3 test/run_phone.py out/Polka-*.apk"""
import sys,json,time,subprocess,urllib.request,itertools,os
P="ru.polka.nas"; OUT="/tmp/phone"; bad=[]
def ck(ok,what): print(("PASS " if ok else "FAIL ")+what,flush=True); ok or bad.append(what)
def until(f,s=20):
    t=time.time()
    while time.time()-t<s:
        try:
            r=f()
            if r: return r
        except Exception as e: last=e
        time.sleep(.3)
    return None
def steps(E,shot,ck,fp):
    """What does not depend on where the page runs: E evaluates in the page."""
    J=json.dumps; u=lambda js,s=20:until(lambda:E("!!(%s)"%js),s)
    ck(u("document.querySelector('.login')"),"the way in is drawn"); shot("1login")
    E("drawLogin('',{url:'https://127.0.0.1:5001',user:'anna',pass:'p&ss=\\u0451',otp:null,keep:true});document.querySelector('.login .btn.gold').click();1")
    ck(u("document.querySelector('.sh .fp')"),"a certificate made by the NAS itself is asked about"); got=E("(document.querySelector('.sh .fp')||{}).textContent||''"); ck(not fp or fp in got.replace(":","").replace(" ","").lower(),"with its own fingerprint: "+got[:30]); shot("2cert")
    E("[...document.querySelectorAll('.sh .btn.go')].pop().click();1"); ck(u("document.querySelector('.dock')&&S.signed",40),"signed in"); time.sleep(2); E("closeAll();tab('nas');1")
    ck(u("document.querySelectorAll('.tube').length>5",40),"the NAS page with its disks"); time.sleep(1); shot("3nas")
    E("void disksPage();1"); ck(u("document.querySelectorAll('.spage .dr').length>5"),"disks and volumes"); shot("4disks")
    E("closeAll();void dockPage('c');1"); ck(u("document.querySelectorAll('.spage .pair,.spage .pj').length>0"),"containers"); shot("5conts")
    E("closeAll();settings();1"); ck(u("document.querySelectorAll('.sh .opt').length>10"),"settings"); shot("6settings")
    E("closeAll();tab('files');1"); ck(u("document.querySelectorAll('#list [data-k]').length>3",30),"files"); E("go('/\\u0414\\u043e\\u043a\\u0443\\u043c\\u0435\\u043d\\u0442\\u044b');1"); ck(u("S.path&&S.items.length>5",30),"a folder: %s"%E("S.items.length")); time.sleep(1); shot("7files")
    E("tab('nas');1")
    for sk in E("Object.keys(SKINS)"): E("mem.set('skin',%s);theme();draw();1"%J(sk)); time.sleep(.8); ck(u("document.querySelector('#list').innerText.length>80"),"theme "+sk); shot("8"+sk)
    E("mem.set('skin','flow');theme();draw();1")
def main():
    import mock_dsm as M, websocket; os.makedirs(OUT,exist_ok=True)
    sh=lambda *a,**k:subprocess.run(["adb",*a],capture_output=True,text=True,timeout=k.get("t",60)).stdout.strip()
    subprocess.run("openssl req -x509 -newkey rsa:2048 -nodes -keyout /tmp/pk.pem -out /tmp/pc.pem -days 9 -subj /CN=synology 2>/dev/null; cat /tmp/pk.pem /tmp/pc.pem > /tmp/pkc.pem",shell=True,check=True)
    fp=subprocess.run("openssl x509 -in /tmp/pc.pem -noout -fingerprint -sha256",shell=True,capture_output=True,text=True).stdout.split("=")[1].strip().replace(":","").lower()
    M.serve(5901,"/tmp/pkc.pem"); sh("reverse","tcp:5001","tcp:5901")
    print("Android",sh("shell","getprop","ro.build.version.release"),sh("shell","getprop","ro.build.type"),sh("shell","dumpsys webviewupdate | grep -m1 'Current WebView'"))
    ck("Success" in sh("install","-r",sys.argv[1],t=180),"the APK installs"); sh("shell","pm","grant",P,"android.permission.POST_NOTIFICATIONS"); sh("logcat","-c")
    errs=[]; box={}; n=itertools.count(1)
    def link():
        def find():
            pid=sh("shell","pidof",P); s="webview_devtools_remote_"+pid
            if not pid or s not in sh("shell","cat","/proc/net/unix"): return None
            sh("forward","tcp:9333","localabstract:"+s); l=json.load(urllib.request.urlopen("http://127.0.0.1:9333/json",timeout=5)); return pid,[x for x in l if "polka.local" in x["url"]][0]["webSocketDebuggerUrl"]
        r=until(find,60); assert r,"the page of the app is not there"; box["pid"]=r[0]; box["ws"]=websocket.create_connection(r[1],timeout=40,suppress_origin=True); ask("Runtime.enable"); until(lambda:E("document.readyState==='complete'&&typeof closeAll==='function'&&!!document.querySelector('#app').children.length"),40)
    def ask(m,**p):
        i=next(n); box["ws"].send(json.dumps(dict(id=i,method=m,params=p)))
        while True:
            r=json.loads(box["ws"].recv())
            if r.get("method")=="Runtime.exceptionThrown": d=r["params"]["exceptionDetails"]; errs.append(str((d.get("exception") or {}).get("description") or d.get("text"))[:300])
            if r.get("id")==i: return r.get("result") or {}
    def E(js):
        r=ask("Runtime.evaluate",expression=js,returnByValue=True)
        if "exceptionDetails" in r: raise RuntimeError(js[:80]+": "+str(r["exceptionDetails"].get("exception",{}).get("description"))[:200])
        return r.get("result",{}).get("value")
    def shot(k): open(f"{OUT}/{k}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True,timeout=60).stdout)
    start=lambda:sh("shell","am","start","-W","-n",P+"/.MainActivity")
    try:
        start(); link(); steps(E,shot,ck,fp); pid=box["pid"]
        # the look that watches the NAS lives in Java alone: whole, refused in parts, out of reach
        def look(): E("window.lk_=null;native('watchNow').then(r=>{lk_=r},e=>{lk_={bad:String(e)}});1"); until(lambda:E("!!lk_"),90); return E("lk_") or {}
        E("native('watch',{on:true,docker:true}).then(w=>{S.watch=w});1"); time.sleep(1); r=look(); ck(r.get("state") and r["state"][0].get("ok") and not r["state"][0].get("why") and not [x for x in r["silent"] if x["part"]!="arc"],"the look at the NAS goes through: %s"%json.dumps(r)[:400])
        M.NON_ADMIN[0]=True; r=look(); M.NON_ADMIN[0]=False; ck(r.get("state") and r["state"][0].get("ok") and all(x["part"] for x in r["silent"]),"what is refused does not stop the rest: %s"%json.dumps(r)[:400])
        go_=M.H.go
        def cut(self,*a): self.close_connection=True; self.connection.close() # the NAS drops every question
        M.H.go=cut; r=look(); M.H.go=go_
        ck(r.get("state") and r["state"][0].get("why") and [x["why"] for x in r["silent"] if not x["part"]],"out of reach: named, with the reason: %s"%json.dumps(r)[:400]); E("closeAll();watchSheet();1"); time.sleep(1); shot("9watch"); r=look(); ck(r["state"][0].get("ok") and not r["state"][0].get("why"),"and well again when it is back"); E("closeAll();1")
        def ask_(js,s=40): E("window.lk_=null;Promise.resolve(%s).then(r=>{lk_={r}},e=>{lk_={bad:String(e)}});1"%js); until(lambda:E("!!lk_"),s); return E("lk_") or {}
        r=ask_("native('wake',{macs:['00-11-32-AA-BB-CC','00:11:32:AA:BB:CD']})"); ck("home" in (r.get("r") or {}) and "vpn" in r["r"],"the call to wake is sent: %s"%r); r=ask_("native('nasUp',{id:S.cur})"); ck(r.get("r") is True,"the NAS answers: %s"%r); ck(__import__("re").match(r"[0-9a-f]{7,}\+? \d{4}-\d\d-\d\d$",E("S.news.build") or ""),"which build this is: %s"%E("S.news.build")); ck(len((E("S.list[0]") or {}).get("macs") or [])>0,"the cards are remembered: %s"%E("JSON.stringify(S.list[0].wol)"))
        # the work with files outside the app
        E("native('doing',{title:'Copying',text:'100 MB/s',pc:40,chip:'40 %',where:'file'});1"); ck(until(lambda:"Copying" in sh("shell","dumpsys","notification","--noredact"),15),"copying stands in the notifications"); E("native('doing',{good:true,title:'Copied',text:'',where:'file'});1"); ck(until(lambda:"Copying" not in sh("shell","dumpsys notification --noredact | sed -n '/Notification List/,/mSoundNotif/p'"),20),"and leaves them at the end")
        E("void disksPage();1"); until(lambda:E("layers.length")==1); sh("shell","input","keyevent","4"); ck(until(lambda:E("layers.length")==0,8),"the Back button closes a page")
        sh("shell","settings","put","system","accelerometer_rotation","0"); sh("shell","settings","put","system","user_rotation","1"); ck(until(lambda:E("innerWidth>innerHeight"),15),"turned on its side"); time.sleep(1); shot("9side"); sh("shell","settings","put","system","user_rotation","0"); ck(until(lambda:E("innerWidth<innerHeight"),15) and E("S.signed"),"and back, still signed in")
        sh("shell","input","keyevent","3"); time.sleep(4); start(); time.sleep(1); ck(sh("shell","pidof",P)==pid and E("!!document.querySelector('.dock')"),"left and returned: the same app goes on")
        box["ws"].close(); sh("shell","am","force-stop",P); start(); link(); ck(until(lambda:E("!!document.querySelector('.dock')&&S.signed"),40),"after a stop it comes back signed in, the password is read from its safe")
        until(lambda:E("document.querySelectorAll('.tube').length>5"),30); shot("9again")
    except Exception as e: ck(False,"broke off: %r"%e); shot("broken")
    log=sh("logcat","-d","-v","brief",t=120); open(OUT+"/logcat.txt","w").write(log); fall=[l for l in log.splitlines() if "FATAL EXCEPTION" in l or "ANR in "+P in l]
    ck(not fall,"nothing has crashed: %s"%fall[:3]); ck(not errs,"no errors in the page: %s"%errs[:4]); print("phone: %s"%("%d FAILED"%len(bad) if bad else "all right")); sys.exit(1 if bad else 0)
if __name__=="__main__": sys.path.insert(0,"test"); main()
