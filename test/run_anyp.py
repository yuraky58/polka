"""Page test of any other NAS: the way in, its page, and that nothing of DSM is asked or shown."""
src=open('test/run_new.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_new.py','exec'))
an_h=handle; AN=dict(port=9222,key=True,wrong=False,leak=[],logins=[],down=None,at="/mnt/user/*",model="Unraid"); URL="sftp://192.168.1.50:9222"; ME=lambda:CUR[0].startswith("sftp:")
import json as _j
LS=_j.dumps(dict(blockdevices=[dict(name="sda",size=8001563222016,model="WDC WD80EFZZ-68BTXN0",serial="WD-1",type="disk"),dict(name="sdb",size=8001563222016,model="WDC WD80EFZZ-68BTXN0",serial="WD-2",type="disk"),dict(name="sdc",size=4000787030016,model="ST4000VN006",serial="ZW-3",type="disk"),dict(name="nvme0n1",size=1000204886016,model="Samsung SSD 990 EVO",serial="S7",type="disk"),dict(name="loop0",size=12345,type="loop"),dict(name="zram0",size=99999,type="disk")]))
ZP="tank\t16000000000000\t9000000000000\t7000000000000\tONLINE\nfast\t1000000000000\t200000000000\t800000000000\tONLINE\n"
ZS="""  pool: fast
 state: ONLINE
config:

\tNAME                STATE     READ WRITE CKSUM
\tfast                ONLINE       0     0     0
\t  /dev/nvme0n1p2    ONLINE       0     0     0

  pool: tank
 state: ONLINE
  scan: scrub repaired 0B in 05:12:33 with 0 errors on Sun Dec 27 05:12:35 2026
config:

\tNAME           STATE     READ WRITE CKSUM
\ttank           ONLINE       0     0     0
\t  mirror-0     ONLINE       0     0     0
\t    /dev/sda1  ONLINE       0     0     0
\t    /dev/sdb1  ONLINE       0     0     3

errors: No known data errors
"""
SM=lambda d,t,ok=True,pend=0:"@smart %s\n%s\n"%(d,_j.dumps(dict(smart_status=dict(passed=ok),temperature=dict(current=t),ata_smart_attributes=dict(table=[dict(id=5,raw=dict(value=0)),dict(id=197,raw=dict(value=pend))]))))
def disks(root): return "@lsblk\n"+LS+"\n@ini\n@md\nPersonalities : \n@zpool\n"+ZP+"@zstat\n"+ZS+"@warm\nsda 34000\nnvme0n1 41000\n@me\n"+("0\n"+SM("sda",35)+SM("sdb",36,True,8)+SM("sdc",31)+SM("nvme0n1",42) if root else "950\n")
CT=[dict(ID="a1",Names="immich_server",Image="ghcr.io/immich-app/immich-server:release",State="running",Status="Up 3 days (healthy)",Ports="0.0.0.0:2283->2283/tcp, :::2283->2283/tcp",Labels="com.docker.compose.project=immich,x=1"),dict(ID="a2",Names="jellyfin",Image="jellyfin/jellyfin",State="running",Status="Up 2 hours (unhealthy)",Ports="",Labels=""),dict(ID="a3",Names="old-test",Image="nginx",State="exited",Status="Exited (0) 5 weeks ago",Ports="",Labels="")]
def anydo(a):
    op=a["op"]; AN.setdefault("ops",[]).append((op,a["name"],a["root"]))
    if AN.get("doerr"): raise Exception(AN["doerr"])
    if op=="disks": return dict(out=disks(a["root"]))
    if not a["root"]: raise Exception("dsm:407")
    if op=="conts": return dict(out="\n".join(_j.dumps(c) for c in CT))
    if op=="log": return dict(out="2026-12-31T20:01:02.123456789Z Server started <b>x</b>\n2026-12-31T20:01:03.5Z ERROR something failed\n")
    c=next((c for c in CT if c["Names"]==a["name"]),None)
    if c and op in("start","stop","restart"): c.update(State="exited" if op=="stop" else "running",Status="Exited (0) 1 second ago" if op=="stop" else "Up 1 second")
    return dict(out="")
def handle(page,m,a):
    if m=="anyMay":
        for n in NAS:
            if n["id"]==CUR[0]: n["sudo"]=a["on"]
        return state()
    if m=="anyDo": return anydo(a)
    if m=="anyPort": return AN["port"] if AN["port"] in a["ports"] else 0
    if m=="anyLogin":
        AN["logins"].append(dict(a))
        if AN["key"] and not a["trust"]: return dict(need=AN["key"] if AN["key"]=="changed" else "key",fp="SHA256:Zk3v0yJqYw7cB1n8Q2sL5tR9uF4hD6pXaE0mGiKoWvU")
        if AN["wrong"]: raise Exception("auth:400")
        an_h(page,"login",dict(url="http://192.168.1.50:1",user="anna",otp="",pin=None,remember=True,**{"pass":"p&ss=ё"})); NAS[:]=[n for n in NAS if n["id"]!="http://192.168.1.50:1" and n["id"]!=URL]
        NAS.append(dict(id=URL,url=URL,user=a["user"],name="",model=AN["model"],at=AN["at"],signed=True)); CUR[0]=URL; return state()
    if ME() and AN["down"] and m in("api","set"): raise Exception(AN["down"])
    if ME() and m in("api","set"):
        api=str(a["api"]).replace("SYNO.","")
        if api=="Core.System" and a["method"]=="info": return dict(model=AN["model"],up_time="1130:14:05",at=AN["at"])
        if api in("FileStation.List","FileStation.CreateFolder","FileStation.Rename","FileStation.Delete","FileStation.CopyMove","FileStation.Search","FileStation.DirSize","FileStation.Compress","FileStation.Extract","Core.System.Utilization"): return an_h(page,m,a)
        AN["leak"].append(api+" "+str(a["method"])); raise Exception("dsm:102")
    return an_h(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; u=lambda f,ms=9000:until(pg,f,ms); txt=lambda s:pg.locator(s).last.inner_text().replace("\xa0"," "); led=lambda:pg.locator(".lhead .npic").get_attribute("data-st")
    pg.goto("https://polka.local/index.html"); pg.locator(".lrow").first.wait_for(); W(400)
    ck(E("[['192.168.1.20',''],['nas.local:9222',''],['ssh://10.0.0.5/x',''],['[fe80::1]:22',''],['fe80::1',''],['a b',''],['x:99999',''],['','']].map(x=>{const r=anyRead(x[0]);return r?r.host+' '+r.port:'-'}).join('|')")=="192.168.1.20 0|nas.local 9222|10.0.0.5 0|fe80::1 22|fe80::1 0|-|-|-","addresses as people type them")
    shot("an1pick"); B("TrueNAS, Unraid").click(); W(300); shot("an2empty"); f=lambda l,v:pg.get_by_label(l,exact=True).fill(v); go_=lambda:pg.get_by_role("button",name="Войти",exact=True).click()
    ck("Определить самой" in txt(".form"),"the system is found by itself unless told"); pg.locator(".anys").click(); W(250); shot("bn1sys"); pg.locator(".sh .opt",has_text="TrueNAS").click(); W(250); ck("Allow Password" in txt(".anyh"),"told where SSH is switched on"); shot("bn2hint"); pg.locator(".anys").click(); W(200); pg.locator(".sh .opt",has_text="Unraid").click(); W(200)
    go_(); W(100); ck("Заполните" in txt(".form .warn.bad"),"empty fields are named"); f("Адрес NAS","192.168.1.50"); pg.get_by_label("Логин",exact=True).click(); u(lambda:led()=="ok"); ck("порту 9222" in txt(".lhead p"),"the port of TerraMaster is found by itself: "+txt(".lhead p")); f("Логин","anna"); f("Пароль","p&ss=ё"); shot("an3form")
    go_(); u(lambda:pg.locator(".fp").count()==1); W(300); shot("an4key"); ck("впервые" in txt(".sh") and AN["logins"][-1]["trust"] is None,"the key is shown before anything else"); B("Отмена").click(); W(250); AN["wrong"]=True; go_(); W(300); B("Доверять").click(); u(lambda:pg.locator(".form .warn.bad:not([hidden])").count()==1); ck("логин или пароль" in txt(".form .warn.bad"),"a refusal in words"); AN["wrong"]=False
    AN["key"]="changed"; go_(); W(350); ck("после обновления" in txt(".sh"),"a changed key is explained"); shot("an5changed"); B("Доверять").click(); pg.locator(".dock").wait_for(); u(lambda:E("!!(N.vols&&N.vols.length&&N.util)")); W(900); E("closeAll()"); W(200); t=txt("#list"); shot("an6nas"); AN["key"]=True
    ck(AN["logins"][-1]["port"]==9222 and "Работает 47 дней" in t and "свободно" in t and "Процессор" in t,"its page: "+t[:160].replace("\n"," | ")); ck("Можно подключить" in t and "Immich" in t and not any(x in t for x in("DSM","Пакеты","ARC","Камеры")),"nothing of DSM on it"); dock=txt(".dock"); ck("Файлы" in dock and "Заметки" not in dock,"the bar: "+dock.replace("\n"," "))
    E("document.querySelector('#list').scrollTop=900"); W(300); shot("an7nas2"); D("Файлы").click(); W(500); shot("an8files"); ck(E("S.items.length")>1 and "Управление папками" not in txt("#list"),"folders, without the managing of shares"); E("go('/Документы')"); W(500); shot("an9dir")
    pg.locator("[aria-label='Действия: Дача']").first.click(); W(300); t=txt(".sh"); shot("an10menu"); ck(not any(x in t for x in("ссылк","Прошлые версии")) and "Переименовать" in t and "Скачать архивом" in t and "Упаковать" in t and "Хранить на телефоне" in t,"the menu of a folder: "+t.replace("\n"," | ")); back(); W(200)
    pg.locator(".top").get_by_role("button",name="Ещё").click(); W(300); ck("Корзина" in txt(".sh") and "Мои ссылки" not in txt(".sh") and "Новая папка" in txt(".sh"),"the menu above"); back(); W(200); pg.locator("[aria-label='Действия: План электрики.pdf']").first.click(); W(300); pg.locator(".sh .opt",has_text="Удалить").click(); W(300); ck("попадут в корзину Polka" in txt(".sh"),"deleting says where to"); shot("an11del"); back(); W(200)
    D("Фото").click(); W(400); shot("an12photo"); ck("Подключите Immich" in txt("#app"),"photos: Immich is offered"); D("NAS").click(); W(300); B("Настройки").click(); W(350); t=txt(".sh"); shot("an13sets"); ck("Настройки DSM" not in t and "Адрес и папка" in t and "192.168.1.50, /mnt/user/*" in t and "Включить по сети" in t,"settings"); pg.locator(".sh .opt",has_text="Адрес и папка").click(); W(400); ck(pg.get_by_label("Папка на NAS",exact=False).input_value()=="/mnt/user/*" and pg.get_by_label("Адрес NAS",exact=True).input_value()=="192.168.1.50:9222","address and folder can be changed"); f("Пароль","p&ss=ё"); go_(); W(300); B("Доверять").click(); pg.locator(".dock").wait_for(); W(500)
    B("Поиск").first.click(); W(200); pg.locator(".finder input").fill("брандмауэр"); W(200); ck(not any(x.startswith("Правила") for x in pg.locator(".finder .opt").all_inner_texts()),"the search does not offer what is not there"); pg.locator(".finder input").fill("терминал"); W(200); ck(pg.locator(".finder .opt",has_text="Терминал").count()>=1,"and offers what is"); E("closeAll()"); W(200); E("void openTerminal()"); W(400); s=[c[1] for c in st["calls"] if c[0]=="ssh"]; ck(s and s[-1]["port"]==9222,"the terminal goes to the port of this NAS"); E("closeAll()"); W(300)
    AN["down"]="refused"; E("void anyLoad()"); u(lambda:"NAS не отвечает" in txt("#list")); shot("an14off"); AN["down"]=None; E("(()=>{const b=[...document.querySelectorAll('.off button')].find(x=>x.textContent==='Повторить');if(b)b.click()})()"); ck(u(lambda:"Процессор" in txt("#list")),"comes back, by the button or by itself"); AN["down"]="anychanged:SHA256:abc"; E("void anyLoad()"); u(lambda:pg.locator(".fp").count()==1); ck("другой ключ" in txt(".sh"),"a key changed after an update leads to the way in"); AN["down"]=None; E("closeAll()"); f("Пароль","p&ss=ё"); go_(); W(300); B("Доверять").click(); pg.locator(".dock").wait_for(); W(400)
    ck(AN["logins"][-1]["sys"]=="","the choice goes with the address: "+str([x["sys"] for x in AN["logins"]]))
    # disks in the form of DSM
    Z=E("(t)=>{const s=anySt(t);return [s.disks.map(d=>[d.id,d.temp,d.status,d.smart_status,d.blind].join()),s.storagePools.map(p=>[p.id,p.device_type,p.disks.join('+'),p.status].join()),s.volumes.map(v=>[v.id,v.status,v.size.total-v.size.used].join())]}",disks(True)); ck(Z==[["sda,35,normal,normal,false","sdb,36,attention,warning,false","sdc,31,normal,normal,false","nvme0n1,42,normal,normal,false"],["tank,ZFS MIRROR,sda+sdb,normal","fast,ZFS,nvme0n1,normal"],["tank,normal,7000000000000","fast,normal,800000000000"]],"ZFS: %s"%Z)
    md="@lsblk\n"+LS+"\n@md\nmd0 : active raid1 sdb1[1](F) sda1[0]\n      976630464 blocks super 1.2 [2/1] [U_]\n      [==>..]  recovery = 12.6% (1/2)\nmd1 : active (auto-read-only) raid5 sda2[0] sdb2[1] sdc2[2]\n      1 blocks [3/3] [UUU]\n"; Z=E("(t)=>{const s=anySt(t);return [s.storagePools.map(p=>[p.id,p.device_type,p.disks.join('+'),p.status].join()),s.volumes.map(v=>v.status),s.disks.map(d=>d.status)]}",md); ck(Z==[["md0,RAID 1,sdb+sda,degrade","md1,RAID 5,sda+sdb+sdc,normal"],["repairing","normal"],["normal","crashed","normal","normal"]],"md: %s"%Z)
    un="@lsblk\n"+LS+'\n@ini\n["parity"]\nname="parity"\ndevice="sda"\nstatus="DISK_OK"\ntype="Parity"\ntemp="33"\n["disk1"]\nname="disk1"\ndevice="sdb"\nstatus="DISK_DSBL"\ntype="Data"\ntemp="*"\nfsSize="7811939620"\nfsUsed="100"\n["cache"]\nname="cache"\ndevice="nvme0n1"\nstatus="DISK_OK"\ntype="Cache"\nfsType="btrfs"\nfsSize="976000000"\nfsUsed="500"\n'; Z=E("(t)=>{const s=anySt(t);return [s.storagePools.map(p=>[p.id,p.device_type,p.disks.join('+'),p.status].join()),s.disks.map(d=>d.temp+d.status)]}",un); ck(Z==[["Array,Unraid,sda+sdb,degrade","cache,BTRFS,nvme0n1,normal"],["33normal","0degrade","0normal","0normal"]],"Unraid: %s"%Z); ck(E("(()=>{const s=anySt('garbage\\n@lsblk\\n{broken\\n@zpool\\nx');return s.disks.length+s.storagePools.length})()")==0,"odd answers do no harm")
    AN["ops"].clear(); E("N.st=null;N.stAt=0;void anyLoad()"); u(lambda:"Диски" in txt("#list")); W(300); E("document.querySelector('#list').scrollTop=500"); W(200); shot("bn3nas"); ck(all(not o[2] for o in AN["ops"]),"no rights of an administrator are used unasked"); pg.locator(".dkc").click(); W(500); t=txt(".spage"); ck("SMART не прочитан" in t and "Показать здоровье" in t and "tank" in t,"disks without SMART say so: "+t[:200].replace("\n"," | ")); shot("bn4disks"); pg.locator(".spage .opt",has_text="Показать здоровье").click(); W(300); shot("bn5sudo"); B("Разрешить").click(); W(600); t=txt(".spage"); ck("Диск 2: Требует внимания" in t,"a bad disk is seen: "+t[:160].replace("\n"," | ")); shot("bn6disks")
    pg.locator(".spage .dr").nth(1).click(); W(300); pg.locator(".sh .opt",has_text="Короткая проверка").click(); W(300); ck(("test","sdb",True) in AN["ops"],"a test is started: %s"%AN["ops"][-2:]); pg.locator(".spage .opt",has_text="tank").click(); W(300); pg.locator(".sh .btn").last.click(); W(400); ck(("scrub","tank",True) in AN["ops"],"and a check of a pool"); E("closeAll()"); W(200)
    E("void anySudo(false).then(()=>dockPage())"); W(500); ck("Нужны права" in txt(".spage"),"containers ask for the rights"); B("Разрешить").click(); W(300); pg.locator(".sh .btn.go").click(); W(600); t=txt(".spage"); ck("2 из 3 работают" in t and "immich_server" in t and "проверка здоровья не проходит" in t,"containers: "+t[:200].replace("\n"," | ")); shot("bn7conts"); pg.locator(".spage .row",has_text="immich_server").click(); W(600); t=txt(".spage"); shot("bn8cont"); ck("Server started <b>x</b>" in t and "2283" in t and "Консоль" in t,"a container with its log"); B("Остановить").click(); W(250); pg.locator(".sh .btn.del").click(); W(700); ck(("stop","immich_server",True) in AN["ops"] and "Остановлен" in txt(".spage"),"stopped after a question"); B("Запустить").click(); W(700); ck("Работает" in txt(".spage"),"and started"); back(); W(200); AN["doerr"]="dsm:102"; E("void anyDocks()"); W(400); ck("Docker не найден" in txt(".spage"),"no Docker"); AN["doerr"]="dsm:9011"; back(); W(200); E("void anyDocks()"); W(400); ck("sudo" in txt(".spage") and E("anyRoot()")==False,"rights refused: told why, and not used again"); AN["doerr"]=None; E("closeAll()"); W(200)
    # the bin and archives
    D("Файлы").click(); E("go('/Документы')"); W(500); st["calls"].clear(); pg.locator("[aria-label='Действия: Архив писем.zip']").first.click(); W(250); pg.locator(".sh .opt",has_text="Удалить").click(); W(250); pg.locator(".sh .btn.del").click(); u(lambda:any(c[1].get("method")=="start" and "Delete" in str(c[1].get("api")) for c in st["calls"])); c=[c[1] for c in st["calls"] if "Delete" in str(c[1].get("api"))][0]; ck(c["params"].get("bin")=="true","deleted into the bin %s"%c["params"]); W(500); pg.locator("[aria-label='Действия: Дача']").first.click(); W(250); pg.locator(".sh .opt",has_text="Упаковать").click(); W(300); shot("bn9pack"); t=txt(".sh"); ck("tar.gz" in t and "Пароль" not in t,"packing: "+t.replace("\n"," | ")); E("closeAll()"); W(200); D("NAS").click(); W(300)
    for k,t in (("home","light"),("flow","light"),("panel","dark"),("dusk","dark")): E(f"mem.set('skin','{k}');mem.set('theme','{t}');theme();draw()"); W(400); shot("an_"+k); ck(E("[...document.querySelectorAll('#live button')].every(b=>getComputedStyle(b).pointerEvents==='none')") and (k!="panel" or not pg.locator("#live .k3").is_visible()),k+": figures lead nowhere")
    E("mem.set('skin','ice');mem.set('theme','dark');theme()"); pg.set_viewport_size(dict(width=1280,height=800)); W(500); shot("an15wide"); o=E("[document.documentElement.scrollWidth,innerWidth]"); ck(o[0]<=o[1],"nothing sticks out on a wide screen"); pg.set_viewport_size(dict(width=412,height=892)); W(300)
    # back to a Synology: all is as before
    ck(not AN["leak"],"DSM is not asked for anything: %s"%sorted(set(AN["leak"]))[:8]); an_h(None,"login",dict(url="http://192.168.1.10:5000",user="anna",otp="",pin=None,remember=True,**{"pass":"p&ss=ё"})); CUR[0]=URL; E("native('switch',{id:'http://192.168.1.10:5000'}).then(v=>{setState(v);return enter()})"); u(lambda:E("!!(N.st&&N.st.disks)")); W(500); E("closeAll()"); t=txt("#list"); ck("Настройки DSM" in t and "Контейнеры" in t and "Диски" in t and "Заметки" in txt(".dock") and E("T.port")==22 or print(t[:200],E("T.port")),"a Synology beside it is as it was"); B("Настройки").click(); W(300); ck("Настройки DSM" in txt(".sh") and "Питание" in txt(".sh"),"its settings too")
    print("errors:",errs)
main(go)
