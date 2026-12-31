"""Page test of 8.38.8: few disks, a photo tab without its package, the pace of moving, one frame round a field, why a NAS was not looked at."""
src=open('test/run_lots.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_lots.py','exec'))
lt_h=handle; NOFOTO_=[False]; MV=dict(on=False,n=0,big=True); ST=[]; BADT=[]
def handle(page,m,a):
    api=str(a.get("api") or "").replace("SYNO.",""); me=str(a.get("method",""))
    if NOFOTO_[0] and api.startswith(("Foto.","FotoTeam.")): raise Exception("dsm:102")
    if m=="thumbTest" and BADT: BADT.append(a)
    if m=="thumbTest" and BADT and a.get("space")=="SYNO.Foto" and len([1 for x in BADT[1:] if x.get("space")=="SYNO.Foto" and x["size"]==a["size"]])<=BADT[0]: raise Exception("notdsm")
    if m=="has" and NOFOTO_[0] and "Foto" in str(a): return dict(max=0)
    if m=="watch" and ST: return dict(lt_h(page,m,a) or {},state=ST)
    if MV["on"] and api=="FileStation.CopyMove":
        if me=="start": MV["n"]=0; return {"taskid":"mv1"}
        if me=="stop": MV["on"]=False; return {}
        MV["n"]+=1; k=min(.98,.1+MV["n"]*.02); r={"finished":not MV["go"],"progress":k,"path":"/x"}
        if MV["big"]: r.update(processed_size=int(14e9*k),total=int(14e9))
        return r
    return lt_h(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; login(pg); u=lambda f,ms=9000:until(pg,f,ms); sh=lambda:pg.locator(".shade:not(.bye) .sh").last; home=lambda:(E("closeAll();tab('nas')"),W(300)); home(); u(lambda:E("!!(N.st&&N.st.disks)"))
    # few disks
    E("""window.few=n=>{const s=N.st0=N.st0||N.st;N.st={...s,disks:s.disks.slice(0,n).map((d,i)=>({...d,status:'normal',smart_status:'normal',temp:[30,35,41,38][i],model:['WD140EFGX-68B0GN0','ST14000NM001G-2KJ103','Samsung SSD 990 PRO with Heatsink 2TB'][i]||'x'}))};draw()}""")
    for sk in E("Object.keys(SKINS)"):
        bad=[]
        for w,hh in ((320,700),(360,800),(412,892),(1280,800)):
            pg.set_viewport_size({"width":w,"height":hh}); E("k=>{mem.set('skin',k);theme();draw()}",sk)
            for n in (1,2,3,4):
                E("n=>few(n)",n); W(60)
                r=E("""()=>{const o=[],l=document.querySelector('#list');if(l.scrollWidth>l.clientWidth+1)o.push('page');document.querySelectorAll('.lies').forEach(c=>{const r=c.getBoundingClientRect();c.querySelectorAll('*').forEach(e=>{const q=e.getBoundingClientRect();if(q.width&&(q.right>r.right+1||q.left<r.left-1))o.push((e.className||e.tagName)+' sticks out')});c.querySelectorAll('.lie').forEach(e=>{if(e.getBoundingClientRect().width<r.width-2)o.push('narrow')});c.querySelectorAll('i').forEach(e=>{if(e.getBoundingClientRect().width<r.width*.4)o.push('bar '+e.getBoundingClientRect().width)})});return o}"""); bad+=[f"{w} n{n} {x}" for x in r]
                k=pg.locator(".lies .lie").count(); t=pg.locator("#list .tube:not(.lie)").count()
                if k+t and not (k==n if n<4 else t==4): bad.append(f"{w} n{n}: lying {k}, standing {t}")
                if n==2 and w in (360,1280): E("document.querySelector('.lies')?.scrollIntoView({block:'center'})"); shot(f"few_{sk}_{w}")
        ck(not bad,f"{sk}: up to three disks lie down over the whole card {bad[:4]}")
    pg.set_viewport_size({"width":360,"height":800}); E("mem.set('skin','ice');N.st=N.st0;theme();draw()")
    # photos without the package
    NOFOTO_[0]=True; E("""favVer={};F.view='feed';tab('photos');photosReload();window.seen_=0;new MutationObserver(()=>{if(document.querySelector('.host .skg'))seen_++}).observe(document.body,{childList:true,subtree:true});1"""); ck(u(lambda:T("Synology Photos не установлен").count()==1),"said once"); E("seen_=0")
    for v in ("Люди","Избранное","Видео","Лента","Люди","Лента"):
        pg.locator(".chip",has_text=v).first.click(); W(30); a=T("Synology Photos не установлен").count(); W(220); ck(a==1 and T("Synology Photos не установлен").count()==1 if v not in ("Избранное",) else T("Synology Photos не установлен").count()==1,"the same words under "+v)
    ck(E("seen_")==0,"no grey squares in between: %s"%E("seen_")); NOFOTO_[0]=False; E("favVer={}"); pg.locator(".chip",has_text="Люди").first.click(); W(100); pg.locator(".chip",has_text="Лента").first.click(); ck(u(lambda:T("Synology Photos не установлен").count()==0 and pg.locator(".host img,.host .cell,.host [data-i]").count()>0),"installed meanwhile: it appears by itself"); ck(E("F.none")=="","and is no longer held for missing")
    # moving
    E("closeAll();tab('files');go('')"); W(500); MV.update(on=True,go=True); E("window.mv_=task('CopyMove',3,{path:['/a/x'],dest_folder_path:J('/b')},'Перемещаем').then(r=>window.end_=r);1"); ck(u(lambda:sh().count()==1 and "из 13 ГБ" in sh().inner_text().replace("\xa0"," ")),"how much of how much"); ck(u(lambda:"/с" in sh().inner_text() and "осталось" in sh().inner_text()),"the speed and what is left: "+sh().inner_text().replace("\n"," | ")); shot("few_mv")
    B("Свернуть").click(); ck(u(lambda:pg.locator("#job").count()==1 and "/с" in pg.locator("#job").inner_text()),"put away: the strip goes on with it"); W(300); shot("few_strip"); pg.locator("#job").click(); ck(u(lambda:sh().count()==1 and "Перемещаем" in sh().inner_text()) and pg.locator("#job").count()==0,"a tap opens the window again"); B("Свернуть").click(); W(250); MV["go"]=False; ck(u(lambda:E("window.end_")is True and pg.locator("#job").count()==0),"the end clears the strip")
    MV.update(on=True,go=True,big=False); E("end_=null;void task('CopyMove',3,{path:['/a/x'],dest_folder_path:J('/b')},'Копируем').then(r=>window.end_=r);1"); ck(u(lambda:sh().count()==1 and "%" in sh().inner_text() and "/с" not in sh().inner_text()),"no sizes from DSM: only the share"); B("Остановить").click(); ck(u(lambda:E("end_")is False),"it can still be stopped")
    ck(E("""(()=>{const t={pts:[],done:0,all:0,pc:0};for(let i=0;i<30;i++)taskPace(t,{progress:i/100,processed_size:i*1e8,total:1e10},1e6+i*1000);return [Math.round(t.speed/1e6),taskSay(t).includes('осталось')]})()""")==[100,True],"a hundred megabytes a second are a hundred")
    # why a NAS was not looked at
    ST[:]=[dict(nas="DS723+",ok=1767180000000),dict(nas="F4 SSD",why="timeout",at=1767180000000,ok=1767100000000)]; E("s=>{S.watch={...S.watch,on:true,state:s};closeAll();tab('nas');watchSheet()}",ST); W(200); t=sh().inner_text(); ck("F4 SSD: не отвечает" in t and "Последняя удачная проверка" in t,"the sheet says which NAS is out of reach"); NOW.clear(); NOW.update(found=0,silent=[dict(nas="F4 SSD",part="",why="timeout"),dict(nas="DS723+",part="copy",why="dsm:105"),dict(nas="DS723+",part="log",why="dsm:105")],state=ST); sh().get_by_role("button",name="Проверить сейчас").click(); u(lambda:"не проверено" in sh().inner_text()); t=sh().inner_text(); ck("F4 SSD: не отвечает" in t and "DS723+, не проверено: резервные копии, журнал входов. Недостаточно прав" in t and "DS723+: проверено" in t,"each by itself: "+t[-330:].replace("\n"," | ")); ck(pg.locator("#toast").inner_text()=="","nothing covers the settings"); W(300); shot("few_watch"); ck("Повторите позже" not in t,"no empty advice")
    E("closeAll()"); W(200); ck(E("[watchWhy('auth:400'),watchWhy('cert:x'),watchWhy('auth:491')].map(x=>x.slice(0,12))")==["нужен новый ","сертификат и","DSM ещё запу"],"what to do in each case")
    # the report
    E("closeAll()"); BADT[:]=[1]; E("void diagnose()"); u(lambda:"Экран:" in sh().inner_text(),40000); t=pg.locator(".fp").last.inner_text().replace("\xa0"," "); l=[x for x in t.split("\n") if "превью sm" in x or "Проверка уведомлений" in x or "Download Station" in x or "Заметки" in x]; ck("без превью 1 из" in t,"one photo without a preview is not a fault of all: %s"%l); ck("NAS 1:" in t and "NAS 2: timeout" in t and "F4" not in t,"how each NAS was looked at, without names"); NOFOTO_[0]=False; BADT[:]=[]; E("closeAll()"); W(200)
    # one frame round a field
    E("closeAll();addNas?.()") if E("typeof addNas==='function'") else E("drawLogin('')"); W(400)
    if pg.locator(".lf input").count()==0 and B("Ввести адрес").count(): B("Ввести адрес").click(); W(300)
    bad=[]
    for sk in E("Object.keys(SKINS)"):
        E("k=>{mem.set('skin',k);theme()}",sk)
        for i in range(pg.locator(".lf input").count()):
            x=pg.locator(".lf input").nth(i); x.focus(); pg.keyboard.press("Shift"); r=x.evaluate("e=>[getComputedStyle(e).outlineStyle,getComputedStyle(e.closest('.lf')).boxShadow]"); bad+=[] if r[0]=="none" and r[1]!="none" else [(sk,i,r)]
    ck(pg.locator(".lf input").count()>=3 and not bad,"a field has one frame: %s %s"%(pg.locator(".lf input").count(),bad[:2])); shot("few_login"); ck(not errs,f"no script errors {errs[:3]}")
main(go)
