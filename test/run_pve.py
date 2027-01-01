"""Page test of Proxmox: the way in, its page, machines, copies and disks, and that nothing of DSM or of files is asked."""
src=open('test/run_new.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_new.py','exec'))
import time as _t
pv_h=handle; PV=dict(pin=True,wrong=None,logins=[],leak=[],ops=[],down=None,right=True,many=True); URL="pve://192.168.1.30:8006"; ME=lambda:CUR[0].startswith("pve:"); FP="5F:1C:AA:03:77:D2:18:9E:44:B0:61:2C:8D:E9:30:7F:5F:1C:AA:03:77:D2:18:9E:44:B0:61:2C:8D:E9:30:7F"; GB=2**30
G=[dict(type="qemu",vmid=100,name="home-assistant",node="pve1",status="running",cpu=.04,maxcpu=2,mem=2.1*GB,maxmem=4*GB,maxdisk=32*GB),dict(type="qemu",vmid=101,name="windows-11",node="pve1",status="stopped",cpu=0,maxcpu=4,mem=0,maxmem=8*GB),dict(type="lxc",vmid=110,name="immich",node="pve1",status="running",cpu=.31,maxcpu=4,mem=3.2*GB,maxmem=6*GB),dict(type="lxc",vmid=111,name="jellyfin",node="pve2",status="running",cpu=.12,maxcpu=4,mem=1.4*GB,maxmem=4*GB),dict(type="lxc",vmid=112,name="<b>dns</b>",node="pve2",status="running",cpu=0,maxcpu=1,mem=.1*GB,maxmem=.5*GB),dict(type="lxc",vmid=113,name="nginx",node="pve2",status="running",cpu=.01,maxcpu=1,mem=.2*GB,maxmem=.5*GB),dict(type="qemu",vmid=102,name="ubuntu-test",node="pve2",status="stopped",maxmem=2*GB),dict(type="qemu",vmid=900,name="template",node="pve1",status="stopped",template=1)]
now=int(_t.time()); TK=[dict(upid="UPID:pve1:1:1:1:vzdump:100:root@pam:",id="100",starttime=now-7200,endtime=now-6900,status="OK"),dict(upid="UPID:pve1:1:1:2:vzdump:110:root@pam:",id="110",starttime=now-90000,endtime=now-86000,status="job errors"),dict(upid="UPID:pve1:1:1:3:vzdump::root@pam:",id="",starttime=now-180000,endtime=now-176000,status="OK")]
def res():
    if not PV["right"]: return []
    n=[dict(type="node",node="pve1",status="online",cpu=.17,maxcpu=8,mem=18*GB,maxmem=32*GB,uptime=1900800),dict(type="node",node="pve2",status="online",cpu=.94,maxcpu=4,mem=7*GB,maxmem=16*GB,uptime=90000)]
    s=[dict(type="storage",storage="local",node="pve1",disk=41*GB,maxdisk=94*GB),dict(type="storage",storage="local-zfs",node="pve1",disk=300*GB,maxdisk=900*GB),dict(type="storage",storage="nas-backup",node="pve1",shared=1,disk=3880*GB,maxdisk=4000*GB),dict(type="storage",storage="nas-backup",node="pve2",shared=1,disk=3880*GB,maxdisk=4000*GB),dict(type="storage",storage="off",node="pve2")]
    return n+G+s if PV["many"] else n[:1]+[g for g in G if g["node"]=="pve1"]+s[:3]
def pvedo(a):
    op=a["op"]; PV["ops"].append((op,a.get("id",""),a.get("kind","")))
    if PV["down"]: raise Exception(PV["down"])
    if op=="state": return dict(all=res(),version=dict(version="9.1.1"),cluster=[dict(type="cluster",name="home")] if PV["many"] else [dict(type="node")])
    if op=="copies": 
        if not PV["right"]: raise Exception("dsm:105")
        return dict(tasks=TK if a["node"]=="pve1" else [])
    if op=="tasklog": return dict(log=[dict(n=1,t="INFO: starting new backup job"),dict(n=2,t="ERROR: Backup of VM 110 failed - <i>no space left</i>")])
    if op=="disks": return dict(disks=[dict(devpath="/dev/nvme0n1",model="Samsung SSD 990 PRO",size=1000204886016,health="PASSED",wearout=97),dict(devpath="/dev/sda",model="ST4000VN006",size=4000787030016,health="FAILED!",wearout="N/A")])
    g=next(g for g in G if str(g["vmid"])==a["id"]) if a.get("id") else None
    if op=="guest": return dict(now=dict(status=g["status"],cpu=g["cpu"],cpus=g["maxcpu"],mem=g["mem"],maxmem=g["maxmem"],maxdisk=32*GB,uptime=200000),config=dict(onboot=1,tags="home;prod",description="# Умный дом\n<b>важно</b>"),net=dict(result=[{"name":"lo","ip-addresses":[{"ip-address":"127.0.0.1"}]},{"name":"eth0","ip-addresses":[{"ip-address":"192.168.1.61"},{"ip-address":"fe80::1"}]}]) if a["kind"]=="qemu" and g["status"]=="running" else None)
    if op=="task": return dict(task=dict(status="stopped",exitstatus=PV.get("exit","OK")))
    g["status"]="running" if op in("start","reboot") else "stopped"; return dict(upid="UPID:pve1:1:1:9:x:100:root@pam:")
def handle(page,m,a):
    if m=="pveDo": return pvedo(a)
    if m=="anyPort": return 0
    if m=="pveLogin":
        PV["logins"].append(dict(a))
        if PV["pin"] and not a["pin"]: raise Exception("cert:"+FP)
        if PV["wrong"]: raise Exception(PV["wrong"])
        NAS[:]=[n for n in NAS if n["id"]!=URL]; NAS.append(dict(id=URL,url=URL,user=a["user"],name="",model="Proxmox VE",signed=True)); CUR[0]=URL; return state()
    if ME() and m in("api","set"): PV["leak"].append(str(a["api"])+" "+str(a["method"])); raise Exception("dsm:102")
    return pv_h(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; u=lambda f,ms=9000:until(pg,f,ms); txt=lambda s:pg.locator(s).last.inner_text().replace("\xa0"," "); f=lambda l,v:pg.get_by_label(l,exact=True).fill(v); go_=lambda:pg.get_by_role("button",name="Войти").click()
    pg.goto("https://polka.local/index.html"); pg.locator(".lrow").first.wait_for(); W(300)
    B("TrueNAS, Unraid").click(); W(200); f("Адрес NAS","192.168.1.30"); pg.locator(".anys").click(); W(200); pg.locator(".sh .opt",has_text="Proxmox").click(); W(300); ck("Proxmox VE" in txt(".form h1") and pg.get_by_label("Адрес сервера",exact=True).input_value()=="192.168.1.30" and pg.get_by_label("Логин или имя токена",exact=True).input_value()=="root@pam","chosen in the list of systems, the address goes along"); shot("pv1form")
    go_(); W(150); ck("Заполните" in txt(".form .warn.bad") and not PV["logins"],"empty fields are named"); f("Пароль или секрет токена","p&ss"); go_(); u(lambda:pg.locator(".fp").count()==1); W(200); shot("pv2cert"); ck(FP in txt(".fp"),"the certificate is shown first")
    PV["wrong"]="pve:tfa"; B("Доверять").click(); u(lambda:"второй фактор" in txt(".form .warn.bad")); ck(PV["logins"][-1]["pin"]==FP and PV["logins"][-1]["port"]==8006,"a second factor: what to do is said"); shot("pv3tfa"); PV["wrong"]=None; PV["pin"]=False; f("Логин или имя токена","root"); go_()
    u(lambda:"immich" in txt("#list")); W(500); t=txt("#list"); shot("pv4page"); ck(PV["logins"][-1]["user"]=="root@pam","a name without a realm gets the usual one"); ck("кластер home" in t and "pve2" in t and "5 из 7 работают" in t and "<b>dns</b>" in t and "template" not in t and t.count("nas-backup")==2 and "почти заполнен" in t,"its page: "+t[:230].replace("\n"," | ")); ck("не удалась: immich" in t and pg.locator(".dock").count()==0,"the machine whose last copy failed is named, no bar with one button")
    E("document.querySelector('#list').scrollTop=900"); W(250); shot("pv5more"); B("Показать все: 7").click(); W(400); shot("pv6all"); pg.locator(".spage .row",has_text="home-assistant").click(); W(500); t=txt(".spage"); shot("pv7vm"); ck("192.168.1.61" in t and "127.0.0.1" not in t and "ядер: 2" in t and "важно" in t and "<b>" not in t and "Удалась" in t,"a machine: "+t[:300].replace("\n"," | "))
    PV["ops"].clear(); B("Выключить").click(); W(250); ck(not any(o[0]=="shutdown" for o in PV["ops"]),"asked first"); shot("pv8ask"); pg.locator(".sh .btn.del").click(); u(lambda:"Остановлена" in txt(".spage")); ck(("shutdown","100","qemu") in PV["ops"],"switched off softly"); PV["exit"]="start failed: no memory"; B("Запустить").click(); ck(u(lambda:"no memory" in E("document.body.innerText")),"a failure of the task is told in its words"); PV["exit"]="OK"; W(300); E("closeAll()"); W(300)
    pg.locator("#list .opt",has_text="Резервные копии").click(); W(400); t=txt(".spage"); shot("pv9copies"); ck("По расписанию" in t and "Не удалась" in t and "immich" in t,"copies: "+t[:160].replace("\n"," | ")); pg.locator(".spage .row",has_text="immich").click(); W(400); shot("pv10log"); ck("<i>no space" in txt(".clog"),"the journal of a copy is plain text"); E("closeAll()"); W(200); pg.locator("#list .opt",has_text="Диски").click(); W(400); t=txt(".spage"); shot("pv11disks"); ck("FAILED!" in t and "ресурс 97%" in t,"disks"); E("closeAll()"); W(200)
    B("Настройки").first.click(); W(300); t=txt(".sh"); shot("pv12sets"); ck(not any(x in t for x in("DSM","Автозагрузка","Синхронизация","Скорость передач")) and "192.168.1.30, root@pam" in t,"settings: only what it has"); E("closeAll()"); W(200); B("Поиск").first.click(); W(200); pg.locator(".finder input").fill("брандмауэр"); W(200); ck(not any(x.startswith("Правила") for x in pg.locator(".finder .opt").all_inner_texts()),"the search offers nothing of DSM"); E("closeAll()"); W(200)
    E("watchSheet()"); W(250); ck("Контейнеры на других NAS" not in txt(".sh"),"no switch for what is not there"); E("closeAll()"); W(200); PV["down"]="refused"; E("void pveLoad()"); u(lambda:"Сервер не отвечает" in txt("#list")); shot("pv13off"); PV["down"]=None; pg.locator(".off button",has_text="Повторить").click(); ck(u(lambda:"immich" in txt("#list")),"comes back")
    PV["right"]=False; E("N.pcop=undefined;void pveLoad()"); u(lambda:"PVEAuditor" in txt("#list")); shot("pv14none"); ck("PVEAuditor" in txt("#list"),"no rights: what to do is said"); PV["right"]=True; PV["many"]=False; E("void pveLoad()"); u(lambda:"Сервер" in txt("#list") and "immich" in txt("#list")); W(300); shot("pv15one")
    for k,t in (("home","light"),("panel","dark"),("dusk","dark")): E(f"mem.set('skin','{k}');mem.set('theme','{t}');theme();draw()"); W(300); shot("pv_"+k)
    E("mem.set('skin','ice');mem.set('theme','dark');theme()"); pg.set_viewport_size(dict(width=1280,height=800)); W(400); shot("pv16wide"); o=E("[document.documentElement.scrollWidth,innerWidth]"); ck(o[0]<=o[1],"nothing sticks out on a wide screen"); pg.set_viewport_size(dict(width=360,height=780)); W(300); o=E("[document.documentElement.scrollWidth,innerWidth]"); ck(o[0]<=o[1],"nor on a narrow one")
    ck(not PV["leak"],"DSM is not asked for anything: %s"%sorted(set(PV["leak"]))[:8]); E("native('switch',{id:'http://192.168.1.10:5000'}).then(v=>{setState(v);return enter()})"); W(200); PV["down"]="auth:400"; CUR[0]=URL; E("native('switch',{id:'"+URL+"'}).then(v=>{setState(v);return enter()})"); u(lambda:pg.locator(".form .warn.bad:not([hidden])").count()==1); ck("не принял" in txt(".form .warn.bad"),"a password that is no longer good leads to the form")
    print("errors:",errs)
main(go)
