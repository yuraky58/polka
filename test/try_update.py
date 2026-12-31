import sys,json,time,subprocess,urllib.request,websocket
P="ru.polka.nas"
sh=lambda *a:(lambda r:(r.stdout+r.stderr).strip())(subprocess.run(["adb",*a],capture_output=True,text=True,timeout=200))
def look(name):
    print(name,"install:",sh("install","-r",f"/tmp/{name}.apk")[-120:]); 
    for go in range(2):
        sh("shell","am","start","-W","-n",P+"/.MainActivity"); 
        for _ in range(60):
            try:
                pid=sh("shell","pidof",P); sh("forward","tcp:9333","localabstract:webview_devtools_remote_"+pid); l=json.load(urllib.request.urlopen("http://127.0.0.1:9333/json",timeout=5)); w=[x for x in l if "polka.local" in x["url"]][0]["webSocketDebuggerUrl"]; break
            except Exception: time.sleep(1)
        ws=websocket.create_connection(w,timeout=40,suppress_origin=True); time.sleep(6)
        js="(async()=>{const t=await (await fetch('nas.js').catch(()=>({text:()=>'x'}))).text();return JSON.stringify({mine:S.news&&S.news.mine,lie:typeof lie,tasks:typeof TASKS,watchTold:typeof watchTold,fetched:t.includes('lies'),len:t.length,css:[...document.styleSheets].flatMap(s=>[...s.cssRules]).some(r=>String(r.selectorText).includes('.lies'))})})()"
        ws.send(json.dumps(dict(id=1,method="Runtime.evaluate",params=dict(expression=js,awaitPromise=True,returnByValue=True))))
        while True:
            r=json.loads(ws.recv())
            if r.get("id")==1: break
        print(name,"start",go+1,sh("shell","dumpsys package ru.polka.nas | grep versionName"),json.dumps(r.get("result",{}).get("result",{}).get("value")),flush=True); ws.close(); sh("shell","input","keyevent","3"); time.sleep(1)
        if go==0: pass
        else: time.sleep(4)
        if go==0: sh("shell","am","force-stop",P)
for n in sys.argv[1:]: look(n)
print(sh("shell","run-as",P,"ls") [:100]); print(sh("root")); time.sleep(3); print(sh("shell","find /data/data/ru.polka.nas -iname '*cache*' -maxdepth 4 | head -20"))
