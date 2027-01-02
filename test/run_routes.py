"""Page test of 8.38: rules on the router, access profiles, taking a disk out, the timetable of snapshots, pictures that are only on the phone."""
import copy
src=open('test/run_six.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_six.py','exec'))
real=handle; L=[]; Z=dict(pf=[],acl=[],px=[],snap={},usb=[],busy=False,deaf=False,qc=True,upnp=True,tick=0)
def cp(x): return json.loads(json.dumps(x))
def handle(page,m,a):
    api=str(a.get("api") or "").replace("SYNO.",""); me=a.get("method"); d=a.get("data") or a.get("params") or {}
    if m in("set","syno","api") and me not in("get","list","load"): L.append((api,me,cp(d)))
    if m=="phoneInfo": return dict(_display_name="Shot.jpg",_size="559000",relative_path="DCIM/Screenshots/",width="1220",height="2712",make="Xiaomi",model="Xiaomi 15",f="1.62",time="0.0145",iso="320")
    if api=="Core.PortForwarding.Rules":
        if Z.get("nort"): raise Exception("dsm:4300")
        if me=="load": return cp(Z["pf"]) if Z.get("bare") is None else {"list":cp(Z["pf"])}
        if me=="save":
            assert d["task_id_suffix"]=="PF" and [r["id"] for r in d["rules"]]==list(range(len(d["rules"]))) and all(set(r)=={"id","enable","rule_id","ds_port","router_port","router_protocol","service_name","force","serviceid"} and not isinstance(r["serviceid"],dict) for r in d["rules"]),d
            Z["tick"]=2; Z["next"]=None if Z["deaf"] else [dict(r,serviceid=dict(id=r["serviceid"])) for r in d["rules"]]; return dict(task_id="PF1")
        if me=="save_status":
            assert d["task_id"]=="PF1"; Z["tick"]-=1
            if Z["tick"]>0: return dict(status="processing")
            if Z["next"] is not None: Z["pf"]=[{k:v for k,v in r.items() if k!="id"} for r in Z["next"]]
            return dict(status="finish")
    if api=="Core.AppPortal.AccessControl":
        if me=="list": return dict(entries=cp(Z["acl"]))
        if me=="create": Z["acl"].append(dict(d["entry"],UUID="a%d"%(len(Z["acl"])+1))); return {}
        if me=="update": i=[k for k,x in enumerate(Z["acl"]) if x["UUID"]==d["entry"]["UUID"]][0]; Z["acl"][i]=d["entry"]; return {}
        if me=="delete": Z["acl"]=[x for x in Z["acl"] if x["UUID"] not in d["uuids"]]; return {}
    if api=="Core.AppPortal.ReverseProxy":
        if me=="list": return dict(entries=cp(Z["px"]))
        if me=="update": Z["px"]=[d["entry"] if x["UUID"]==d["entry"]["UUID"] else x for x in Z["px"]]; return {}
    if m=="has" and "QuickConnect" in str(a.get("api")): return dict(yes=True,max=3)
    if api=="Core.QuickConnect" and me in("get","set"):
        Z.setdefault("qv",[]).append((me,a["version"]))
        if a["version"]!=2: raise Exception("dsm:103")
        if me=="set": Z["qc"]=d["enabled"]; return {}
        return dict(enabled=Z["qc"],server_alias="mynas")
    if api=="Core.QuickConnect.Upnp":
        if me=="get": return dict(enabled=Z["upnp"])
        Z["upnp"]=d["enabled"]; return {}
    if api=="Core.Share.Snapshot" and me in("get_schedule","set_schedule"):
        s=Z["snap"].setdefault(d["name"],dict(enable_snapshot_schedule=False,schedule={},task_id=-1))
        if me=="get_schedule": return cp(dict(s,schedule=dict(s["schedule"],next_trigger_time="2026-12-31 03:00",x_store_config="1")))
        assert not any("store_config" in k or k=="next_trigger_time" for k in d["schedule"]) and d["task_id"]==s["task_id"],d
        s.update(enable_snapshot_schedule=d["enable_snapshot_schedule"],schedule=d["schedule"],task_id=7 if s["task_id"]==-1 else s["task_id"]); return {}
    if api.startswith("Core.ExternalDevice.Storage."):
        if me=="list": return dict(devices=cp(Z["usb"]) if api.endswith("USB") else [])
        assert me=="eject" and d=={"dev_id":"usb1"} and api.endswith("USB")
        if not Z["busy"]: Z["usb"]=[]
        return {}
    return real(page,m,a)
R=lambda name,rp,dp,sid,on=True:dict(rule_id=rp,service_name=name,router_port=str(rp),ds_port=str(dp),router_protocol="tcp",serviceid=dict(id=sid),enable=on,force=False)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; t=lambda:pg.locator(".spage").last.inner_text(); sh=lambda:pg.locator(".sh").last; u=lambda f,ms=9000:until(pg,f,ms); row=lambda s:pg.locator(".spage").last.locator(".row",has_text=s).first; O_=lambda s:sh().locator(".opt",has_text=s).first; toast=lambda:pg.locator("#toast").inner_text(); go_=lambda:sh().locator(".btn.go, .btn.del").last
    login(pg); W(500); Z["pf"][:]=[R("DSM",5001,5001,"dsm"),R("SMB",445,445,"cifs"),R("Кино",8096,8096,"custom",False)]
    # rules on the router
    E("void portsPage()"); ck(u(lambda:"Кино" in t()),"the rules: "+t()[:260].replace("\n"," | ")); ck("не для интернета: SMB" in t() and "Закрыт" in row("Кино").inner_text(),"what is dangerous, what is closed"); shot("rt1")
    row("SMB").click(); W(200); O_("Закрыть").click(); W(250); ck("перестанет вести на NAS" in sh().inner_text() and "Похоже" not in sh().inner_text(),"asks first"); go_().click(); ck(u(lambda:"Порт закрыт" in toast()),"closed: "+toast()); W(400); ck([(r["service_name"],r["enable"]) for r in Z["pf"]]==[("DSM",True),("SMB",False),("Кино",False)],"the others are as they were: %s"%[(r["service_name"],r["enable"]) for r in Z["pf"]])
    row("SMB").click(); W(200); O_("Удалить").click(); W(250); go_().click(); ck(u(lambda:"Правило удалено" in toast()),"taken away"); W(400); ck([r["service_name"] for r in Z["pf"]]==["DSM","Кино"] and "SMB" not in t(),"and only that one")
    row("Кино").click(); W(200); O_("Открыть").click(); W(250); ck("всему интернету" in sh().inner_text(),"opening says what it means"); Z["deaf"]=True; go_().click(); ck(u(lambda:"осталось прежним" in toast()),"a router that did not listen is not called done: "+toast()); Z["deaf"]=False; W(300)
    row("DSM").click(); W(200); Z["pf"][0]["router_port"]="5002"; O_("Закрыть").click(); W(250); n=len(L); go_().click(); ck(u(lambda:"изменился" in toast()) and len(L)==n,"changed meanwhile: nothing is written: "+toast()); ck(E("[pfPort('5000-5010,80',5001),pfPort('80',5001),pfPort('5001',5001)].join()")=="true,false,true","ports in ranges")
    ck(E("(()=>{const o=S.url;S.url='https://nas.example.org:5001';const a=pfMine({router_port:'5001'}),b=pfMine({router_port:'80'});S.url='https://192.168.1.5:5001';const c=pfMine({router_port:'5001'});S.url=o;return [a,b,c].join()})()")=="true,false,false","its own way is known"); back(); W(200)
    Z["nort"]=True; E("void portsPage()"); ck(u(lambda:"не управляет роутером" in t()),"no router set up"); back(); Z["nort"]=False; Z["bare"]=True; E("void portsPage()"); ck(u(lambda:"Кино" in t()),"a bare list too"); back(); Z["pf"][:]=[{"x":1}]; E("void portsPage()"); ck(u(lambda:"незнакомой форме" in t()),"an unknown shape is not touched"); back()
    # QuickConnect opens ports
    E("void gform('Core.QuickConnect')"); ck(u(lambda:"Открывать порты самому" in t()),"QuickConnect with its ports"); shot("rt2"); pg.locator(".spage").last.locator("label",has_text="Открывать порты самому").locator("input").click(); W(100); pg.locator(".spage").last.locator(".savebar .go").click(); W(250); go_().click(); ck(u(lambda:"Сохранено и проверено" in toast()) and Z["upnp"] is False,"off, the service stays"); W(300); back()
    ck(not any(x[0]=="Core.QuickConnect" for x in L),"the service itself is not written")
    # the newest version does not know how to read it: an older one is asked, and written by
    ck(Z["qv"][:3]==[("get",99),("get",2),("get",2)] and all(v==2 for _,v in Z["qv"][1:]),"an older version is found once and kept: %s"%Z["qv"][:5]); E("void gform('Core.QuickConnect')"); u(lambda:"QuickConnect ID" in t()); pg.locator(".spage").last.locator("label",has_text="QuickConnect").locator("input[type=checkbox]").first.click(); W(100); pg.locator(".spage").last.locator(".savebar .go").click(); W(250); go_().click(); ck(u(lambda:"Сохранено и проверено" in toast()) and Z["qc"] is False,"the service off"); W(300); back(); Z["upnp"]=True; ck(E("GSRC.upnp().then(u=>u.enabled)") is False,"and the check knows that its ports are closed then"); Z["qc"]=True; ck(E("GSRC.upnp().then(u=>u.enabled)") is True,"on: they count"); ck(E("dset('Core.QuickConnect','nothing').then(()=>'ok',e=>e)") in("dsm:103","dsm:102"),"a command that no version has is still an error"); L[:]=[x for x in L if x[0]!="Core.QuickConnect"]
    # the check leads to the pages, not to DSM
    dsm=E("GCHK.filter(c=>['smart','upnp','ports'].includes(c[0])).map(c=>{const x=c[4]({smart:{enabled:false},upnp:{enabled:true},ports:[{enable:true,ds_port:'8096',router_port:'8096'}]});return x&&x.go===fullDsm}).join()"); ck(dsm=="false,false,false","fixed in Polka: "+dsm)
    # access profiles
    Z["px"][:]=[dict(UUID="u1",description="Кино",frontend=dict(fqdn="kino.example.org",port=443,protocol=1,acl=None,https=dict(hsts=False)),backend=dict(fqdn="localhost",port=8096,protocol=0),customize_headers=[],proxy_read_timeout=60)]
    last=lambda:pg.locator(".spage").last; adr=lambda:last().locator(".aclr .nm").all_inner_texts(); act=lambda:last().locator(".aclr .mt").all_inner_texts(); sb=lambda:last().locator(".savebar .go"); add=lambda:last().locator(".opt",has_text="Добавить адреса").click()
    E("void aclPage()"); ck(u(lambda:"Профилей нет" in t()),"no profiles"); last().get_by_role("button",name="Новый профиль доступа").click(); W(300); ck("KeenDNS" in t() and len(adr())==3 and act()==["Разрешить"]*3,"a list, with the networks of a home in it: %s"%adr())
    for x in ("192.168.0.0/16","10.0.0.0/8","172.16.0.0/12"): last().locator(".aclr .pgb",has_text=x).click(); W(200); O_("Удалить").click(); W(200)
    add(); W(200); sh().locator("input").first.fill("192.168.1.0/24, 10.0.0.300"); go_().click(); W(200); ck("10.0.0.300" in sh().inner_text() and adr()==[],"a wrong address"); sh().locator("input").first.fill("192.168.1.7/24, 10.8.0.5 fd00::/8"); go_().click(); W(300); ck(adr()==["192.168.1.0/24","10.8.0.5","fd00::/8"],"several at once: %s"%adr()); add(); W(200); sh().locator("input").first.fill("10.8.0.5"); go_().click(); W(200); ck("Уже есть" in sh().inner_text(),"not twice"); E("layers.at(-1).close()"); W(300)
    sb().click(); ck(u(lambda:"Профиль создан" in toast()),"made: "+toast()); ck(Z["acl"][0]["rules"]==[dict(address="192.168.1.0/24",access=True),dict(address="10.8.0.5",access=True),dict(address="fd00::/8",access=True),dict(address="",access=False)],"the rest is refused last: %s"%Z["acl"][0]["rules"]); W(300); ck("разрешено: 3, остальные не проходят" in t(),"in the list: "+t()[-120:].replace("\n"," | ")); shot("rt4")
    Z["acl"].append(dict(UUID="odd",name="Особый",rules=[dict(address="1.2.3.4",access=False),dict(address="",access=True)])); E("layers[layers.length-1].reload()"); u(lambda:"Особый" in t()); ck("запрещено: 1, остальные проходят" in t(),"deny some, let the rest in"); row("Особый").click(); W(300); ck(act()==["Запретить"] and last().locator("select").input_value()=="y" and last().locator(".savebar").is_hidden(),"an ordered one is shown as it is")
    add(); W(200); sh().locator("input").first.fill("1.2.3.0/24"); go_().click(); W(300); last().locator(".aclr .pgb",has_text="1.2.3.0/24").click(); W(200); shot("rt3a"); O_("Запретить").click(); W(200); g=last().locator(".aclr .grab").nth(1); g.focus(); pg.keyboard.press("ArrowUp"); W(200); ck(adr()==["1.2.3.0/24","1.2.3.4"] and act()==["Запретить"]*2,"denied and moved up: %s %s"%(adr(),act())); shot("rt3"); last().locator(".aclr .pgb",has_text="1.2.3.0/24").click(); W(200); O_("Разрешить").click(); W(200); sb().click(); ck(u(lambda:"Профиль изменён" in toast()) and Z["acl"][1]=={"UUID":"odd","name":"Особый","rules":[dict(address="1.2.3.0/24",access=True),dict(address="1.2.3.4",access=False),dict(address="",access=True)]},"the order and the actions are written: %s"%Z["acl"][1]); W(300)
    row("Особый").click(); W(300); last().locator("select").select_option("n"); W(200); Z["acl"][1]["rules"][0]["access"]=False; sb().click(); ck(u(lambda:"тем временем изменили" in toast()),"changed elsewhere: nothing is written"); ck(Z["acl"][1]["rules"][2]["access"] is True,"and it stays"); E("layers.at(-1).close(true);layers.at(-1).reload()"); W(400); row("Особый").click(); W(300); last().locator("select").select_option("n"); W(200); sb().click(); W(300); ck("не пустит никого" in sh().inner_text(),"a wall is asked about"); E("layers.at(-1).close()"); W(300); last().locator("select").select_option("y"); W(200); ck(last().locator(".savebar").is_hidden(),"as it was: nothing to save"); last().locator(".opt",has_text="Удалить профиль").click(); W(250); go_().click(); ck(u(lambda:"Профиль удалён" in toast()) and len(Z["acl"])==1,"deleted"); E("closeAll()"); W(200)
    E("void proxyPage()"); u(lambda:"Кино" in t()); row("Кино").click(); W(200); O_("Изменить").click(); ck(u(lambda:"Кого пускать" in sh().inner_text()),"a rule can have a profile"); shot("rt5"); sh().locator("select").nth(2).select_option(label="Только из дома"); go_().click(); ck(u(lambda:"Правило изменено" in toast()) and Z["px"][0]["frontend"]["acl"]=="a1","kept by the rule: %s"%Z["px"][0]["frontend"]); W(300); back(); E("void aclPage()"); ck(u(lambda:"правила: Кино" in t()),"who uses it"); row("Только из дома").click(); W(200); ck(last().locator(".opt",has_text="Удалить профиль").count()==0 and "Кино" in t(),"one in use is not deleted"); E("closeAll()"); W(200)
    # snapshots
    E("void snapPage('photo')"); ck(u(lambda:"Снять сейчас" in t()),"snapshots of a folder"); pg.locator(".spage").last.get_by_role("button",name="Расписание").click(); W(250); shot("rt6"); ck("правило хранения" in sh().inner_text(),"what takes old ones away"); sh().locator("input[type=time]").fill("02:30"); sh().locator(".dow button").nth(5).click(); sh().locator("select").select_option(label="Каждые 6 ч"); go_().click(); ck(u(lambda:"Расписание сохранено" in toast()),"saved: "+toast()+" "+(sh().inner_text() if sh().count() else "")); s=Z["snap"]["photo"]; ck(s["schedule"]["week_name"]=="0,1,2,3,4,5" and s["schedule"]["hour"]==2 and s["schedule"]["last_work_hour"]==20 and s["schedule"]["repeat_hour"]==6 and s["enable_snapshot_schedule"],"as chosen: %s"%s); W(400)
    pg.locator(".spage").last.get_by_role("button",name="Расписание").click(); W(250); ck(sh().locator("input[type=time]").input_value()=="02:30","read back"); sh().locator("input[type=checkbox]").click(); go_().click(); ck(u(lambda:"Расписание выключено" in toast()) and s["task_id"]==7 and s["schedule"]["hour"]==2,"off, its hour is kept"); W(300); s["schedule"]["date_type"]=1; E("layers[layers.length-1].reload()"); W(600); pg.locator(".spage").last.get_by_role("button",name="Расписание").click(); W(250); ck("сложнее" in sh().inner_text(),"an unusual one is left alone"); E("closeAll()"); W(200)
    # a disk
    Z["usb"][:]=[dict(dev_id="usb1",dev_title="USB Disk 1",status="normal",total_size_mb=1000,partitions=[dict(share_name="usbshare1",filesystem="ext4",total_size_mb=1000,used_size_mb=10)])]; E("mem.set('usb:'+S.cur,null);tab('nas');devsLoad(true)"); u(lambda:"USB Disk 1" in pg.locator("#list").inner_text()); E("N.copies=null;usbSheet(mem.get('usb:'+S.cur).l[0])"); W(300); shot("rt7"); Z["busy"]=True; E("window.wait=ms=>new Promise(r=>setTimeout(r,Math.min(ms,30)))") if E("(()=>{try{return Object.getOwnPropertyDescriptor(window,'wait')!==undefined}catch(e){return false}})()") else None
    O_("Извлечь").click(); W(250); ck("прервётся" in sh().inner_text(),"asks"); go_().click(); ck(u(lambda:"не отсоединяйте его" in sh().inner_text(),25000),"a busy disk: DSM says done, Polka does not"); shot("rt8"); go_().click(); W(200); Z["busy"]=False; E("void usbOut(mem.get('usb:'+S.cur).l[0])"); W(250); go_().click(); ck(u(lambda:"можно отсоединить" in sh().inner_text()),"out"); go_().click(); W(300); ck("USB Disk 1" not in pg.locator("#list").inner_text(),"and off the page")
    # only on the phone
    E("void phoneInfo({phone:5,name:'Shot.jpg',size:0,mtime:1767000000000,video:false})"); ck(u(lambda:"1220 × 2712" in sh().inner_text()),"facts from the gallery"); x=sh().inner_text(); shot("rt9"); ck("Xiaomi 15" in x and "DCIM/Screenshots" in x and "на NAS его ещё нет" in x and "F1.6" in x,"camera and folder: "+x.replace("\n"," | "))
    ck(not errs,"no script errors %s"%errs[:3])
main(go)
