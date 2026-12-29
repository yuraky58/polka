"""Page test of 8.34: a new container by search, by name, by a command, a project; stages, journal, failures."""
src=open('test/run_six.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_six.py','exec'))
real=handle; W_={}; LOG=[]
def world():
    W_.clear(); LOG.clear(); W_.update(c={"old":dict(image="nginx:latest",status="running",profile=dict(name="old",image="nginx:latest"),State={})},img={"nginx:latest":dict(id="sha:n",size=50000000)},pull=None,ticks=3,fail="",start="",dead=False,proj={},build=0,nostat=False,tail="",asks={})
def handle(page,m,a):
    api=str(a.get("api") or "").replace("SYNO.",""); me=str(a.get("method","")); q=a.get("data") or a.get("params") or {}; un=lambda x:json.loads(x) if isinstance(x,str) and x[:1]=='"' else x
    if m=="text" and api=="Docker.Project": LOG.append(("build",un(q["id"]))); return {"text":W_["tail"] or " Container web Created\n Container web Started\nExit Code: 0\n"}
    if m=="copy": LOG.append(("copy",a["text"])); return None
    if m=="set" and api=="Entry.Request.Polling": W_["polls"]=W_.get("polls",0)+1; return {"admin":["SYNO_DOCKER_IMAGE_PULL1"] if W_.get("live",0)>=W_["polls"] else [],"user":[]}
    if api=="Core.DSMNotify" and "told" in W_: return {"items":[dict(time=int(time.time())+1,level="NOTIFICATION_INFO",title="DockerPull",className="x",isEncoded=False,msg=["docker.io/"+W_["told"]])]} 
    if m=="set" and api=="Docker.Log": return {"logs":[dict(level="err",time=time.strftime("%Y/%m/%d %H:%M:%S",time.localtime(time.time()+1)),event=W_.get("journal",""),user="SYSTEM"),dict(level="err",time="2020/01/01 10:00:00",event="old trouble with nginx",user="x")]}
    if m not in("set","syno","api") or not api.startswith("Docker."): return real(page,m,a)
    if me not in("list","get","pull_status","search","tags"): LOG.append((api.split(".")[1],me,json.loads(json.dumps(q))))
    if api=="Docker.Registry":
        if me=="search":
            if q["q"]=="down": raise Exception("dsm:1200")
            return {"data":[dict(name="someone/jelly",description="fan",star_count=3,is_official=False),dict(name="jellyfin/jellyfin",description="The media server",star_count=900,is_official=True)],"total":2}
        if W_["fail"]=="tags": raise Exception("dsm:114")
        return {"tags":["10.9","latest"],"total":2}
    if api=="Docker.Image":
        if me=="list": return {"images":[dict(dict(repository=k.rsplit(":",1)[0],tags=[k.rsplit(":",1)[1]],upgradable=False,virtual_size=v["size"]),**v) for k,v in W_["img"].items()]}
        if me=="get": return W_["asks"]
        if me=="pull_start":
            if W_["fail"]=="114": raise Exception("dsm:114")
            W_["pull"]=[q["repository"]+":"+q["tag"],W_["ticks"]]; return {"task_id":"SYNO_DOCKER_IMAGE_PULL1"}
        if me=="pull_status":
            if W_.get("quote") and q["task_id"][:1]!='"' or W_.get("deaf"): raise Exception("dsm:117")
            if W_["nostat"]:
                p=W_["pull"]; p[1]-=1
                if p[1]<=0: W_["img"][p[0]]=dict(id="sha:x",size=1)
                raise Exception("dsm:103")
            p=W_["pull"]; p[1]-=1; fin=p[1]<=0
            if fin and W_["fail"]!="gone" and (p[0] not in W_["img"] or W_.get("renew")): W_["img"][p[0]]=dict(id="sha:"+p[0],size=90000000)
            return dict(finished=fin,downloaded=(W_["ticks"]-p[1])*30000000,repository=p[0],tag="")
    if api=="Docker.Project":
        if me=="list": return W_["proj"]
        if me=="create":
            if W_["fail"]=="proj": raise Exception("dsm:2100")
            W_["proj"]["p9"]=dict(id="p9",name=q["name"],status="RUNNING",containerIds=[],content=q["content"]); return {"id":"p9","name":q["name"]}
        if me=="get": return W_["proj"][q["id"]]
    if api=="Docker.Container.Log": return {"logs":[dict(created="2026-12-29T20:00:00Z",stream="stderr",text="Error: cannot read /config"),dict(created="2026-12-29T19:59:59Z",stream="stdout",text="starting")] if W_["dead"] else []}
    if api=="Docker.Container.Resource": return {"resources":[]}
    if api=="Docker.Network": return {"network":[]}
    if api=="Docker.Container":
        n=un(q.get("name"))
        if me=="list": return {"containers":[dict(name=k,id="id-"+k,image=v["image"],status=v["status"],State=v["State"]) for k,v in W_["c"].items()]}
        if me=="get": v=W_["c"][n]; return {"profile":v["profile"],"details":{"State":{"Running":v["status"]=="running"},"HostConfig":{"Memory":v["profile"].get("memory_limit",0)},"Mounts":[]}}
        if me=="create":
            if W_["fail"]=="create": raise Exception("dsm:1202")
            p=q["profile"]; p=json.loads(p) if isinstance(p,str) else p; W_["c"][p["name"]]=dict(image=p["image"],status="stopped",profile=p,State={}); return {}
        if me=="start":
            if W_["start"]: W_["c"][n]["State"]=dict(Error=W_["start"],ExitCode=128); raise Exception("dsm:1301")
            W_["c"][n]["status"]="running"
            if W_["dead"]: W_["c"][n].update(status="stopped",State=dict(ExitCode=1))
            return {}
        if me=="stop": W_["c"][n]["status"]="stopped"; return {}
        if me=="delete":
            if q.get("preserve_profile") in(True,"true"): W_["c"][n]["status"]="stopped"
            else: W_["c"].pop(n)
            return {}
    return {}
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; t=lambda:pg.locator(".spage").last.inner_text(); sh=lambda:pg.locator(".sh").last; u=lambda f,ms=12000:until(pg,f,ms); opt_=lambda s:(sh().locator(".opt",has_text=s).first.click(),W(300)); put=lambda i,v:sh().locator("input,textarea").nth(i).fill(v); pl=lambda q:pg.locator('.spage').last.locator(q.strip()); one=lambda s:s.replace("\n"," | ")
    login(pg); W(500); E("mem.set('contwait',300);PG.step=350;1"); P_=lambda s:E("s=>{try{return runRead(s)}catch(e){return e.say||String(e)}}",s)
    r=P_("""docker run -d \\\n  --name=sonarr -e PUID=1000 -e "TZ=Etc/UTC" \\\n -p 8989:8989 -p 53:53/udp -p 127.0.0.1:81:80 -p 9000-9002:9000-9002 -v /volume1/docker/sonarr:/config -v /path/to/tv:/tv:ro -v data:/var/lib/x -v /var/run/docker.sock:/var/run/docker.sock:ro \\\n --mount type=bind,source=/volume2/video,target=/video,readonly --restart unless-stopped -m 512m --cap-add NET_ADMIN --device=/dev/dri:/dev/dri --user 1000:100 lscr.io/linuxserver/sonarr --verbose "a b" """); d=r["d"]
    ck(d["name"]=="sonarr" and d["image"]=="lscr.io/linuxserver/sonarr:latest" and d["cmd"]=="--verbose 'a b'" and [(e["key"],e["value"]) for e in d["env_variables"]]==[("PUID","1000"),("TZ","Etc/UTC")],"a command: name, image, variables, arguments"); ck([(p["host_port"],p["container_port"],p["type"]) for p in d["port_bindings"]]==[(8989,8989,"tcp"),(53,53,"udp"),(81,80,"tcp"),(9000,9000,"tcp"),(9001,9001,"tcp"),(9002,9002,"tcp")],"ports, a range too: %s"%d["port_bindings"]); ck([(v.get("host_volume_file") or v.get("host_absolute_path"),v["mount_point"],v["type"]) for v in d["volume_bindings"]]==[("/docker/sonarr","/config","rw"),("/var/run/docker.sock","/var/run/docker.sock","ro"),("/video","/video","ro")],"folders: %s"%d["volume_bindings"])
    ck(r["need"]==["/tv","/var/lib/x"] and any("127.0.0.1" in x for x in r["lost"]) and any("user 1000:100" in x for x in r["lost"]) and d["enable_restart_policy"] and d["memory_limit"]==536870912 and d["CapAdd"]==["NET_ADMIN"] and d["devices"][0]["PathOnHost"]=="/dev/dri","folders without a place and what is lost: %s %s"%(r["need"],r["lost"])); ck(P_("docker run --net host -itd --rm nginx:1.25")["d"]["use_host_network"] is True and P_("docker run -it --rm -p80:80 -eA=b=c nginx")["d"]["env_variables"]==[{"key":"A","value":"b=c"}],"short keys written together")
    ck([P_(x) for x in("ls -la","docker ps","docker run -d","docker run -e","docker run 'x")]==["Команда должна начинаться с docker run."]*2+["В команде нет имени образа.","После -e ничего нет.","В команде не закрыта кавычка."],"nonsense is told apart: %s"%[P_(x) for x in("docker run -d","docker run -e","docker run 'x")])
    ck(E("JSON.stringify(imgAsks({ports:[{port:'8096',protocol:'tcp'},'1900/udp'],volumes:['/config'],env:[{key:'A',value:'1'}]}).ports)")=='[{"c":8096,"t":"tcp"},{"c":1900,"t":"udp"}]' and E("imgAsks({Config:{ExposedPorts:{'80/tcp':{}},Volumes:{'/data':{}},Env:['A=1=2']}}).env[0].value")=="1=2" and E("imgAsks(null).vols.length")==0,"what the image asks for, in any form")
    # by search
    world(); W_["ticks"]=11; E("dockPage('c')"); u(lambda:"old" in t()); pg.locator(".spage .top [aria-label='Новый контейнер']").click(); W(250); shot("fr1"); ck(all(x in sh().inner_text() for x in("Найти образ","docker run","compose","Скачанные образы")),"ways to begin"); opt_("Найти образ"); pl(" input").fill("jelly"); pg.keyboard.press("Enter"); ck(u(lambda:"jellyfin/jellyfin" in t()) and t().index("jellyfin/jellyfin")<t().index("someone/jelly"),"found, the official one first"); shot("fr2")
    pg.locator(".spage").last.locator(".row",has_text="jellyfin/jellyfin").click(); ck(u(lambda:"latest" in sh().inner_text() and "10.9" in sh().inner_text()),"versions, the latest on top"); opt_("latest"); ck(u(lambda:"jellyfin/jellyfin:latest" in t()) and "Образ ещё не скачан" in t() and pl(" input").first.input_value()=="jellyfin","settings before it is made: "+one(t()[:200]))
    pg.locator(".spage").last.locator(".opt",has_text="Добавить порт").click(); W(200); put(0,"8096"); put(1,"8096"); sh().locator(".btn.go").click(); W(200); shot("fr3"); pl(" .btn.wide").click(); W(500); shot("fr4"); x=sh().inner_text(); ck("Скачиваем образ" in x and "Создаём контейнер" in x and "Проверяем, что работает" in x and pg.locator(".sh .wring.go").count()==1 and "1 из 4" in x,"a ring with the stage and the steps: "+one(x[:200])); ck(u(lambda:"скачано" in sh().inner_text(),4000),"how much has come")
    sh().get_by_role("button",name="Свернуть").click(); W(250); E("closeAll();dockPage('c')"); ck(u(lambda:pg.locator(".spage .wrow").count()==1) and "Новый контейнер «jellyfin»" in t(),"put away, it is seen in the list"); shot("fr5"); pg.locator(".spage .wrow").click(); W(200); ck(u(lambda:"Открыть страницу" in sh().inner_text()),"done: what next"); shot("fr6"); c=W_["c"]["jellyfin"]; ck(c["status"]=="running" and c["profile"]["image"]=="jellyfin/jellyfin:latest" and c["profile"]["port_bindings"]==[dict(container_port=8096,host_port=8096,type="tcp")] and any(e["key"]=="TZ" for e in c["profile"]["env_variables"]),"made as asked and runs"); ck([x[:2] for x in LOG]==[("Image","pull_start"),("Container","create"),("Container","start")],"once each: %s"%[x[:2] for x in LOG])
    sh().get_by_role("button",name="Копировать журнал").click(); W(200); j=LOG[-1][1]; ck("Просим DSM скачать jellyfin/jellyfin:latest" in j and "Контейнер создан" in j and "Polka" in j,"the journal: "+one(j[:300])); E("closeAll()")
    # put away and out of sight: the strip on every page, one work and not two, the island
    E("closeAll()"); world(); W_["ticks"]=14; dn=lambda:[a for n,a in st["calls"] if n=="doing"]; n0=len(dn()); E("contPage('old','nginx:latest')"); u(lambda:"Обновить образ" in t()); ck(pg.locator("#job").count()==0,"nothing goes on: no strip"); pg.locator(".spage .opt",has_text="Обновить образ").click(); u(lambda:"Обновить «old»" in sh().inner_text()); sh().locator(".btn.del").click(); u(lambda:"Скачиваем образ" in sh().inner_text()); shot("fj1"); sh().get_by_role("button",name="Свернуть").click(); W(400)
    ck("Обновляем «old»" in pg.locator("#job").inner_text() and "Идёт обновление" in t(),"put away: a strip above the bar, and the page of the container knows"); shot("fj2"); pg.locator(".spage .opt",has_text="Идёт обновление").click(); W(400); ck("Скачиваем образ" in sh().inner_text() and "Обновить «old»?" not in sh().inner_text() and pg.locator("#job").count()==0,"a second tap opens the same work, no question"); E("closeAll();tab('files')"); W(300); ck(pg.locator("#job").count()==1,"on another tab as well"); shot("fj3"); pg.locator("#job").click(); W(300); ck("Скачиваем образ" in sh().inner_text(),"a tap opens the window")
    d=dn()[n0:]; ck(d and d[0]["title"]=="Обновляем «old»" and d[0]["chip"]=="1/3" and not any("good" in x for x in d),"the island is told: "+str(d[0])); sh().get_by_role("button",name="Свернуть").click(); ck(u(lambda:any("good" in x for x in dn()[n0:]),20000) and dn()[-1]["good"] is True and "old" in dn()[-1]["title"],"and how it ended: "+str(dn()[-1])); W(900); ck(pg.locator("#job").count()==0,"the strip goes away")
    ck(E("(async()=>{const real=setTimeout;window.setTimeout=()=>0;const p=wait(30).then(()=>1);window.setTimeout=real;await new Promise(r=>real(r,60));EV.beat();return Promise.race([p,new Promise(r=>real(()=>r(0),200))])})()")==1,"a page whose clock stands is woken by Android")
    # the ring turns evenly through every refresh of the list
    world(); W_["ticks"]=40; E("closeAll();dockPage('c')"); u(lambda:"old" in t()); E("void contUpdate('old','nginx:latest')"); u(lambda:"Обновить «old»" in sh().inner_text()); sh().locator(".btn.del").click(); W(300); sh().get_by_role("button",name="Свернуть").click(); W(300)
    a=E("new Promise(r=>{const o=[],f=()=>{const e=document.querySelector('.wrow .wring');if(e){const m=new DOMMatrix(getComputedStyle(e,'::after').transform);o.push([performance.now(),Math.atan2(m.b,m.a)*180/Math.PI])}o.length<360?requestAnimationFrame(f):r(o)};f()})"); d=[abs(((y[1]-x[1]-(y[0]-x[0])*360/1100+180)%360)-180) for x,y in zip(a,a[1:])]; ck(max(d)<25,"no jump of the ring in %.1f s, at most %d degrees off"%((a[-1][0]-a[0][0])/1000,max(d))); x=pg.locator(".wrow .mt").inner_text(); W(1600); ck(pg.locator(".wrow .mt").inner_text()!=x,"and its time goes second by second"); u(lambda:E("WORK.st")!="run",25000); E("closeAll()")
    # a DSM that says 117 about the task
    upd=lambda:(E("closeAll();void contUpdate('old','nginx:latest')"),u(lambda:"Обновить «old»" in sh().inner_text()),sh().locator(".btn.del").click())
    world(); W_["quote"]=True; W_["renew"]=True; W_["ticks"]=9; upd(); ck(u(lambda:"скачано" in sh().inner_text()),"asked in quotation marks it tells the progress"); u(lambda:E("WORK.st")!="run",15000)
    world(); W_["deaf"]=True; W_["journal"]="Failed to pull image [nginx:latest]: toomanyrequests"; W_["live"]=999; upd(); ck(u(lambda:"toomanyrequests" in sh().inner_text() and "Docker Hub" in sh().inner_text(),15000) and "old trouble" not in sh().inner_text() and set(W_["c"])=={"old"},"a failure is named by the journal of Container Manager, the container is not touched"); shot("fj4")
    world(); W_["deaf"]=True; W_["live"]=2; W_["img"]["nginx:latest"]["upgradable"]=True; upd(); ck(u(lambda:"прекратила скачивание" in sh().inner_text(),20000),"a task that vanished without an image is not waited for half an hour")
    # the same image again: DSM tells of the download, nothing changes in the list, its mark of a newer one hangs on
    world(); W_["deaf"]=True; W_["told"]="nginx"; W_["img"]["nginx:latest"]["upgradable"]=True; n=len(LOG); upd(); ck(u(lambda:"Новой версии нет" in sh().inner_text(),15000) and not [x for x in LOG[n:] if x[1]=="delete"],"downloaded and the same: said at once, the container is not touched"); ck(E("(async()=>{DIMG.at=0;await imgFresh();return imgNew({image:'nginx:latest'})})()")==False,"and the update is not offered again")
    ck(E("(async()=>{const k=cGet;return 1})()")==1 and E("contOld.toString().includes('details')"),"an old container on a new image is looked for")
    # where notifications lead
    g=lambda t:E("t=>{const f=noticeGo({l:[t],k:''});return f?String(f):''}",t)
    for z,w in (("Образ Docker docker.io/linuxserver/radarr скачан","imgOf_"),("Новый образ: linuxserver/radarr","imgOf_"),("Вышел загрузчик Arc 5.0.20, у вас 1.5.10","arcPage"),("Пакеты 18 готовы к обновлению. Нажмите здесь, чтобы запустить Центр пакетов","pkgPage"),("Копия «Фото» не удалась","copiesPage"),("Неудачных попыток входа: 5","loginsPage"),("Движение на камерах","camsPage"),("Том 1 заполнен на 91 %","spacePage"),("Диск 3 нагрелся до 60 °C","tab('nas')"),("Контейнер old неожиданно остановлен","contOf_"),("Вышла Polka 8.35","aboutSheet"),("Просто слова","")): ck((w in g(z)) if w else g(z)=="","«%s» leads to %s"%(z,w or "nowhere"))
    E("closeAll()"); world(); W_["c"]["old"]["image"]="linuxserver/radarr:latest"; E("imgOf_('docker.io/linuxserver/radarr')"); ck(u(lambda:"old" in pg.locator(".spage h1").last.inner_text()),"an image leads to its container"); E("closeAll();imgOf_('docker.io/nginx')"); ck(u(lambda:"Новый контейнер" in t() and "nginx:latest" in t()),"or to itself"); E("closeAll();contOf_('Контейнер old неожиданно остановлен')"); ck(u(lambda:"old" in pg.locator(".spage h1").last.inner_text()),"and a container to its page")
    # Immich is easy to find
    E("closeAll();mediaPage()"); ck(u(lambda:"Immich" in t()),"Immich is among the media services"); shot("fj6"); pg.locator(".spage").last.locator(".row,.line,button",has_text="Immich").first.click(); W(400); ck("Google" in sh().inner_text(),"a tap offers the ways to connect"); shot("fj7")
    E("closeAll()"); world(); E("favSave([]);favToggle({k:'cont',p:'old',n:'old'})"); W(300); ck("вверху вкладки NAS" in pg.locator("#toast").inner_text(),"where favourites are"); E("tab('nas')"); W(500); ck(pg.locator(".favw h3").inner_text()=="Избранное" and pg.locator(".favw .fav").count()==1,"with a heading"); shot("fj5"); E("favSave([])")
    # an image that is there, its folders
    world(); W_["asks"]=dict(ports=[dict(port="80",protocol="tcp")],volumes=["/data"],env=[]); E("contNew('nginx')"); ck(u(lambda:"/data" in t()) and "Выбрать папку на NAS" in t(),"the image waits for a folder"); shot("fr7"); ck(pl(" input").first.input_value()=="nginx","a name from the image"); pl(" input").first.fill("old"); pl(" input").first.press("Tab"); pl(" .btn.wide").click(); W(200); ck("уже есть" in pg.locator("#toast").inner_text(),"a name that is taken"); pl(" input").first.fill("web"); pl(" input").first.press("Tab"); pl(" .btn.wide").click(); W(300); ck("Папки не выбраны" in sh().inner_text(),"what is lost without a folder is told"); sh().locator(".btn").first.click(); W(200)
    E("window.cd_=chooseDir;chooseDir=async()=>'/docker/web'"); pg.locator(".spage").last.locator(".opt",has_text="/data").click(); W(300); W_["start"]="driver failed: Bind for 0.0.0.0:80 failed: port is already allocated"; pl(" .btn.wide").click(); ck(u(lambda:"Порт на NAS уже занят" in sh().inner_text()),"a port that is taken: in plain words"); shot("fr8"); x=sh().inner_text(); ck("не заработал" in x and "1301" in x and "Настройки контейнера" in x and "Удалить контейнер" in x and W_["c"]["web"]["profile"]["volume_bindings"][0]["host_volume_file"]=="/docker/web","the stage, the journal, what to do: "+one(x[:500]))
    opt_("Удалить контейнер"); u(lambda:"Удалить «web»" in sh().inner_text()); sh().locator(".btn.del").click(); ck(u(lambda:"web" not in W_["c"]),"and removed")
    # it falls over
    E("closeAll()"); world(); W_["dead"]=True; E("contNew('nginx')"); u(lambda:"nginx:latest" in t()); pl(" .btn.wide").click(); ck(u(lambda:"сразу остановился" in sh().inner_text()) and "cannot read /config" in sh().inner_text() and "код выхода 1" in sh().inner_text(),"a container that falls over: its own words are shown: "+one(sh().inner_text()[:600])); shot("fr9"); E("closeAll()")
    # pulls that go wrong
    for f,w,n in (("gone","образа ghcr.io/a/b:1 нет","an image that never came"),("114","не приняла запрос на скачивание","a DSM that takes no such request")):
        world(); W_["fail"]=f; W_["ticks"]=1; E("contNew('ghcr.io/a/b:1')"); u(lambda:"ghcr.io/a/b:1" in t()); pl(" .btn.wide").click(); ck(u(lambda:w in sh().inner_text()),n+": "+one(sh().inner_text()[:260])); ck(set(W_["c"])=={"old"},"nothing is made"); E("closeAll()")
    world(); W_["nostat"]=True; W_["ticks"]=3; E("contNew('ghcr.io/a/c:1')"); u(lambda:"ghcr.io/a/c:1" in t()); pl(" .btn.wide").click(); ck(u(lambda:"c1" in W_["c"] and W_["c"]["c1"]["status"]=="running",15000),"without word on the progress the list of images tells"); u(lambda:"Открыть контейнер" in sh().inner_text()); E("closeAll()")
    # a command through the page, a project
    world(); E("contRun()"); W(200); put(0,"docker run nothing"); sh().locator(".btn.go").click(); W(500); E("closeAll();contRun()"); W(200); put(0,"docker ps"); sh().locator(".btn.go").click(); W(200); ck("начинаться с docker run" in sh().inner_text(),"a wrong command is told at once"); put(0,"docker run -d --name x1 --privileged --hostname h -p 81:80 nginx"); sh().locator(".btn.go").click(); ck(u(lambda:"не перенесётся: --hostname h" in t()),"what will not be carried over: "+one(t()[:300])); pl(" .btn.wide").click(); W(250); ck("Дать полные права" in sh().inner_text(),"full rights are asked about"); sh().locator(".btn.del").click(); ck(u(lambda:"Открыть контейнер" in sh().inner_text()) and W_["c"]["x1"]["profile"]["privileged"] is True,"made from the command"); E("closeAll()")
    E("chooseDir=async()=>'/docker/My Site'"); E("projNew()"); W(200); put(0,"image: nginx"); sh().locator(".btn.go").click(); W(200); ck("нет раздела services" in sh().inner_text(),"no services: told"); put(0,"services:\n  web:\n    image: nginx\n"); sh().locator(".btn.go").click(); ck(u(lambda:"Имя проекта" in sh().inner_text()) and sh().locator("input").input_value()=="my-site","a name from the folder"); W_["tail"]="web Pulling\nError response from daemon: manifest unknown\nExit Code: 1\n"; sh().locator(".btn.go").click(); ck(u(lambda:"не собрался" in sh().inner_text()) and "manifest unknown" in sh().inner_text() and "Исправить compose" in sh().inner_text(),"a project that was not built: "+one(sh().inner_text()[:300])); shot("fr10"); opt_("Исправить compose"); ck(u(lambda:"image: nginx" in pg.locator(".spage textarea").input_value()),"leads to its file"); E("closeAll()")
    W_["tail"]=""; W_["proj"].clear(); E("projAsk('services:\\n  web:\\n    image: nginx\\n')"); u(lambda:"Имя проекта" in sh().inner_text()); sh().locator(".btn.go").click(); ck(u(lambda:"Готово" in sh().inner_text() and "Новый проект" in sh().inner_text()) and "p9" in W_["proj"],"a project is made"); W(200); E("closeAll()")
    # the update shows its stages as well
    world(); W_["ticks"]=2; E("void contUpdate('old','nginx:latest')"); u(lambda:"Обновить «old»" in sh().inner_text()); sh().locator(".btn.del").click(); W(400); ck("1 из 3" in sh().inner_text(),"an update has its ring"); ck(u(lambda:"Новой версии нет" in sh().inner_text(),15000) and not [x for x in LOG if x[1] in("stop","delete")],"the same image: nothing is touched: "+one(sh().inner_text()[:200])); E("closeAll()"); world(); W_["ticks"]=2; W_["renew"]=True; E("void contUpdate('old','nginx:latest')"); u(lambda:"Обновить «old»" in sh().inner_text()); sh().locator(".btn.del").click(); ck(u(lambda:"обновлён" in pg.locator("#toast").inner_text()) and [x[1] for x in LOG]==["pull_start","stop","delete","start"],"a new image: %s"%[x[1] for x in LOG]); E("closeAll()"); ck(not errs,"no script errors %s"%errs[:2])
main(go)
