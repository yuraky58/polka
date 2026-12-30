"""Page tests of 7.0: themes, coloured text, terminal colours, backup tasks, snapshots, SSH advice."""
src=open('test/run_new.py',encoding='utf-8').read(); exec(compile(src[:src.index('def go(pg')],'run_new.py','exec'))
real7=handle
def handle(page,m,a):
    if m=="ssh" and st.get("sshfail"): st["sshport"]=a["port"]; raise Exception(st["sshfail"])
    if m=="sshProbe": return "ecdsa"
    if m=="browse": st["url"]=a["url"]; return None
    return real7(page,m,a)
PY='''import os\n# комментарий\ndef size(p: str) -> int:\n    """Размер <b>папки</b>"""\n    return sum(os.path.getsize(f) for f in os.listdir(p)) or 0\n\nprint(f"{size('/tmp')} & готово")\n'''
MD='''# Ремонт кухни\n\nПлан на **январь**, подробности в `smeta.xlsx`.\n\n## Сделать\n\n- [x] Купить розетки\n- [ ] Вызвать *электрика*\n  - после 10 января\n1. Первое\n2. Второе\n\n> Ключи у соседа\n\n| Что | Цена |\n|---|---|\n| Розетки | 4 200 |\n| Кабель | 1 800 |\n\n```bash\nrsync -a /volume1/photo "$DEST" # копия\n```\n\n[Инструкция](https://example.org/a) <script>alert(1)</script>\n'''
LOG="2026-12-24 03:13:37 INFO backup started from 192.168.1.20:5000\\n2026-12-24 03:14:02 WARN retry 2 of 5, /volume1/backup/a.hbk\\n2026-12-24 03:14:40 ERROR Permission denied: \"/volume2/x\"\\nДиск 7: 44 °C, занято 91 %\\n".replace("\\n","\n")
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    for n,t in dict([("size.py",PY),("ремонт.md",MD),("backup.log",LOG),("big.log",LOG*2500)]).items(): M.add("/Документы/"+n,False,len(t),2); M.DATA["/Документы/"+n]=t.encode(); M.FS["/Документы/"+n]["size"]=len(t.encode())
    M.CONF["Core.Terminal"]["enable_ssh"]=True
    login(pg); W(1200); txt=lambda s:pg.locator(s).first.inner_text(); O=lambda s:pg.locator(".opt",has_text=s).first; E=pg.evaluate
    ck(E("document.documentElement.dataset.skin")=="flow","Color OS is the theme from the start"); ck(pg.locator(".hey").count()==0 and "Всё в порядке" not in pg.inner_text("body") and pg.locator(".hero .area").count()==1,"its own home page"); shot("70flow")
    pg.get_by_label("Настройки",exact=True).first.click(); W(400); ck(pg.locator(".skins button").count()==5,"five themes in the settings"); shot("70set")
    for k,n in (("ice","Лёд"),("home","Дом"),("panel","Консоль"),("dusk","Вечер"),("flow","Color OS")):
        pg.get_by_label("Тема "+n).click(); W(500); ck(E("document.documentElement.dataset.skin")==k,"theme "+n); 
    back(); W(300)
    # every theme, light and dark, on every section and shape of the screen: nothing sticks out, no text is cut
    over="""()=>{const W=innerWidth,o=[];for(const e of document.querySelectorAll('#app *')){if(e.closest('svg,.chips,.favs,.crumbs,.segs,.scroll [hidden]'))continue;const r=e.getBoundingClientRect();if(r.width&&r.right>W+1&&getComputedStyle(e).position!=='absolute')o.push(e.className+' '+Math.round(r.right-W))}
      for(const e of document.querySelectorAll('.caps button,.rail button,.btn,.seg button,.dv b,.mx>b,.duo b,.big1,.dial b,.dial button,.tl q'))if(e.scrollWidth>e.clientWidth+1)o.push('CUT '+e.className+' '+e.textContent.slice(0,24));return o.slice(0,6)}"""
    fr2=lambda:E("new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(()=>r())))")
    for (w,hh,nm) in ((360,792,"phone"),(1280,800,"tablet"),(860,945,"fold"),(792,360,"land"),(320,640,"small")):
        pg.set_viewport_size(dict(width=w,height=hh)); W(250)
        for k in ("flow","ice","home","panel","dusk"):
            for th in ("dark","light"):
                E(f"mem.set('skin','{k}');mem.set('theme','{th}');theme();draw();contsLoad()"); fr2()
                for tb in ("nas","files","photos","transfers"):
                    E(f"tab('{tb}')"); fr2(); r=E(over); 
                    if r: ck(False,f"{nm} {k} {th} {tb}: {r}")
                    if tb=="nas" and nm!="small" and k=="ice": pg.screenshot(path=f"/tmp/s/7_{k}_{th}_{nm}_{tb}.png")
                E("tab('nas')")
        ck(True,"looked at "+nm)
    con="""()=>{const L=c=>{const a=c.map(v=>{v/=255;return v<=.03928?v/12.92:((v+.055)/1.055)**2.4});return .2126*a[0]+.7152*a[1]+.0722*a[2]},P=s=>{const c=document.createElement('canvas').getContext('2d');c.fillStyle=s;c.fillRect(0,0,1,1);return[...c.getImageData(0,0,1,1).data].slice(0,3)},R=(a,b)=>{const x=L(P(a)),y=L(P(b));return (Math.max(x,y)+.05)/(Math.min(x,y)+.05)};const s=getComputedStyle(document.documentElement),g=n=>s.getPropertyValue('--'+n).trim(),o=[];for(const n of['ink','soft','petrol','bad'])for(const b of['ground'])if(R(g(n),g(b))<4.5)o.push(n+' '+R(g(n),g(b)).toFixed(2));for(const n of['fg','dim','kw','str','num','fn','type','par','bad'])if(R(g('c-'+n),g('c-bg'))<(n=='dim'?4:4.5))o.push('c-'+n+' '+R(g('c-'+n),g('c-bg')).toFixed(2));return o}"""
    pg.set_viewport_size(dict(width=360,height=792)); W(200)
    for k in ("flow","ice","home","panel"):
        for th in ("dark","light"):
            E(f"mem.set('skin','{k}');mem.set('theme','{th}');theme()"); r=E(con); ck(not r,f"readable colours: {k} {th} {r}")
    E("mem.set('skin','ice');mem.set('theme','dark');theme();draw();contsLoad()"); until(pg,lambda:"работают" in txt("#conts"),4000); ck("2 из 3 работают" in txt("#conts") and pg.locator(".icd .it").count()==13 and pg.locator(".icd .w").count()==1 and pg.locator(".icv .w").count()==1,"ice: containers, disks and volumes, troubles are red")
    ck(pg.locator("#going").is_hidden(),"ice: nothing on its way, no card"); E("window.B0=S.backup;EV.backup({...S.backup,running:true,done:12,total:38,name:'IMG_2041.jpg'})"); ck("12 из 38" in txt("#going") and "32 %" in txt("#going"),"ice: the photo backup is on the page"); E("EV.backup({...S.backup,done:19})"); ck("50 %" in txt("#going"),"ice: it moves"); E("EV.backup(B0)"); ck(pg.locator("#going").is_hidden(),"ice: gone when done")
    E("EV.transfers({active:2,list:[{id:1,kind:'up',state:'run',name:'a.mkv',done:25,size:100},{id:2,kind:'up',state:'wait',name:'b',done:0,size:1}]})"); ck("осталось 2" in txt("#going") and "25 %" in txt("#going") and "a.mkv" in txt("#going"),"ice: uploads too"); E("EV.transfers({active:0,list:[]})")
    ck(E("[...document.querySelectorAll('.acts8 button')].every(b=>b.getBoundingClientRect().height<76)"),"ice: names under the buttons fit in a line")
    E("mem.set('skin','home');mem.set('theme','dark');theme();draw();contsLoad()"); W(500); ck(pg.locator(".tl").count()>1 and pg.locator(".dial").count()==1,"home: tiles and the dial"); 
    if pg.locator(".segs button").count()>1: pg.locator(".segs button").nth(1).click(); W(150); ck("Том" in txt(".dialb h3 small"),"home: one volume on the dial")
    E("mem.set('skin','panel');theme();draw();contsLoad()"); W(500); ck(pg.locator(".mx").count()==4 and pg.locator(".two_ svg").count()==2 and pg.locator(".dn").count()==1,"console: figures, chart and ring"); E("mem.set('skin','flow');theme();draw()"); W(200)
    # ---- coloured files
    pg.locator('[data-t="files"]').click(); E("go('/Документы')"); W(500); row=lambda n:pg.locator("#list .row",has_text=n).first
    row("size.py").click(); W(700); ck(pg.locator(".codev .c-kw").count()>=3 and pg.locator(".codev .c-str").count()>=2 and "<b>папки</b>" in txt(".codev"),"python is coloured and shown as text"); ck(pg.locator(".codev .cl").count()==7,"lines are numbered"); shot("7a_py")
    ck(E("[...document.querySelectorAll('.codev .cl')].map(e=>e.textContent).join('\\n')")==PY.rstrip("\n"),"not a letter is lost")
    B("Изменить").click(); W(300); ck(pg.locator(".code").input_value()==PY,"editing opens the same text"); ck(E("(()=>{const a=document.querySelector('.chl'),b=document.querySelector('.code');b.style.height='auto';const x=b.scrollHeight;b.style.height='';return Math.abs(a.scrollHeight-x)})()")<=24,"coloured layer lies exactly under the text"); pg.locator(".code").fill(PY+"x = 1\n"); W(200); ck(pg.locator(".chl").inner_text().rstrip().endswith("x = 1"),"colours follow the typing"); shot("7b_edit"); B("Сохранить").click(); W(400); ck(M.DATA["/Документы/size.py"].decode()==PY+"x = 1\n","saved"); B("Читать").click(); W(200); ck(pg.locator(".codev .cl").count()==8,"reading shows the change"); back(); W(300)
    row("ремонт.md").click(); W(700); ck(pg.locator(".mdv h2").inner_text()=="Ремонт кухни" and pg.locator(".mdv table").count()==1 and pg.locator(".mck").count()==2 and pg.locator(".mdc .c-type,.mdc .c-dim").count()>0,"markdown is laid out"); ck(pg.locator(".mdv script").count()==0 and "<script>" in txt(".mdv"),"markup from a file stays text"); shot("7c_md"); pg.locator(".mdl").first.click(); W(100); ck(st.get("url")=="https://example.org/a","link opens outside"); B("Исходник").click(); W(200); ck(pg.locator(".codev .cl").count()>20,"source of markdown"); E("mem.set('mdsrc',false)"); back(); W(300)
    row("backup.log").click(); W(500); ck(pg.locator(".codev .c-bad").count()>=2 and pg.locator(".codev .c-dim").count()>=3 and pg.locator(".codev .c-num").count()>=3,"log: errors, times and addresses stand out"); shot("7d_log"); pg.get_by_label("Вид текста").click(); W(300); shot("7e_look"); pg.locator(".sh .seg button",has_text="Fish").click(); W(200); ck(E("getComputedStyle(document.documentElement).getPropertyValue('--c-bg').trim()")=="#0C1016","fish palette"); pg.get_by_label("Больше").click(); W(100); ck(E("mem.get('codesize')")==14,"text size"); back(); W(250); shot("7f_fish"); back(); W(300)
    t0=time.time(); row("big.log").click(); pg.locator(".codev .cl").first.wait_for(); ck(time.time()-t0<3 and pg.locator(".codev .cl").count()<2000,"long file opens piece by piece"); E("document.querySelector('.reader .scroll').scrollTop=1e7"); W(600); ck(pg.locator(".codev .cl").count()>400,"the rest comes while scrolling"); back(); W(300); E("mem.set('pal','dracula');mem.set('codesize',13);codeVars()")
    r=E("""()=>{const bad=[];for(const [f,t] of [['a.json','{"a":1,"b":[true,null,"x<y"]}'],['b.yml','a: 1\\nb: "x" # c'],['c.conf','server {\\n listen 80;\\n}'],['d.conf','[a]\\nb=1'],['Dockerfile','FROM a:1\\nRUN x'],['e.ps1','Get-ChildItem -Path $x | % { "a" }'],['f.sh','for i in 1 2; do echo "$i"; done'],['g.html','<p class="a">&amp; x</p>'],['h.csv','a,b\\n1,2'],['i.txt','просто текст'],['.env','A=1'],['j.xml','<a b="c"/>'],['k.sql','select 1 from t'],['Makefile','a: b\\n\\tcc x']]){const l=langOf({name:f},t);const s=l?hlSpans(t,l):softSpans(t);if(s.map(x=>x[1]).join('')!==t)bad.push(f+' '+l)}return bad}"""); ck(r==[],f"fourteen kinds of files keep their text {r}")
    # ---- terminal
    SSHK[0]=True; pg.locator('[data-t="nas"]').click(); W(300); E("void openTerminal()"); W(900); ck(E("T.on")and E("T.term.options.theme.background")=="#282A36","terminal is on, in Dracula")
    ev("tty","anna@nas:~$ "); ev("tty","df -h\r\n"); ev("tty","/dev/md0 14T 91% /volume1\r\ncat: /x: Permission denied\r\nanna@nas:/volume1$ "); W(400); shot("7g_term")
    p=lambda s:E("s=>{T.sgr=false;T.line='';return ttyPaint(s)}",s); ck("\x1b[92manna@nas\x1b[0m" in p("anna@nas:~$ "),"prompt is coloured"); s="\x1b[1;31mred"; ck(p(s)==s and E("ttyPaint('still red 5')")=="still red 5","colours of programs are left alone"); ck(E("ttyPaint('\\x1b[0m\\n');ttyPaint('a 5%')")!="a 5%","colouring returns after a reset"); strip=E("s=>ttyPaint(s).replace(/\\x1b\\[[\\d;]*m/g,'')","err 5 /a/b \"q\"\r\nx"); ck(strip=='err 5 /a/b "q"\r\nx',"only colours are added")
    back(); W(300)
    for f,w in (("sshalg:kex sntrup761x25519-sha512","нет общих алгоритмов"),("sshdrop","автоблокировка"),("refused","порт не принимает"),("timeout","порт не отвечает")): st["sshfail"]=f; E("void openTerminal()"); W(400); ck(w in txt(".tnote"),"SSH advice: "+f.split(":")[0]); shot("7i_ssh") if f[:6]=="sshalg" else None; back(); W(200)
    M.CONF["Core.Terminal"]["ssh_port"]=2022; st["sshfail"]="refused"; E("void openTerminal()"); W(500); ck(st["sshport"]==2022 and E("T.port")==2022,"the port is taken from DSM"); back(); W(200); M.CONF["Core.Terminal"].update(ssh_port=22,enable_ssh=False); E("void openTerminal()"); W(500); ck("выключен" in txt(".tnote") and B("Включить SSH").count()==1,"SSH is off: offers to turn it on"); st["sshfail"]=None; back(); W(200); M.CONF["Core.Terminal"]["enable_ssh"]=True; E("T.port=22;mem.set('sshport',22)")
    # ---- backup tasks
    E("copiesPage()"); W(900); ck("Снимков: 2" in txt(".spage") and "без снимков" in txt(".spage"),"snapshots are found through version 2"); shot("7j_copies"); pg.locator(".spage .row",has_text="Synology C2").click(); W(900); pt=lambda:pg.locator(".spage").last.inner_text(); ck("Каждый день в 03:00" in pt() and "Документы, photo" in pt(),"task page: timetable and folders"); shot("7k_task")
    X=lambda n:pg.locator(".spage").last.get_by_role("button",name=n); G=lambda n:pg.locator(".sh").last.get_by_role("button",name=n)
    X("Скопировать сейчас").click(); W(1300); ck(M.ACTS[-1]==("backup",2) and X("Приостановить").count()==1,"copy started"); shot("7l_run"); X("Приостановить").click(); W(1300); ck(M.ACTS[-1]==("suspend",2) and X("Продолжить").count()==1,"paused"); X("Продолжить").click(); W(1300); ck(M.ACTS[-1]==("resume",2),"goes on"); X("Прервать").click(); W(200); G("Прервать").click(); W(1300); ck(M.ACTS[-1]==("cancel",2),"cancelled")
    pg.get_by_label("Копировать по расписанию").click(); W(900); ck([t["enable"] for t in M.TASKS if t["name"]=="Synology C2"]==[False,True],"only the timetable of the copy is off"); pg.get_by_label("Проверять целостность").click(); W(900); ck([t["enable"] for t in M.TASKS if t["name"]=="Synology C2"]==[False,False],"the check is off too")
    X("Проверить целостность сейчас").click(); W(250); G("Проверить").click(); W(1300); ck(M.ACTS[-1]==("error_detect",2) and X("Остановить проверку").count()==1,"integrity check"); X("Остановить проверку").click(); W(1300); ck(M.ACTS[-1]==("error_detect_cancel",2),"check stopped")
    X("Журнал задания").click(); W(500); ck("finished successfully" in pt() and "Failed to connect" in pt(),"log of the task"); shot("7m_log"); X("Удалить задание").click(); W(300); pg.locator(".sh input").fill("не то"); G("Удалить").click(); W(200); ck(len(M.BKP)==2,"a wrong name deletes nothing"); pg.locator(".sh input").fill("Synology C2"); G("Удалить").click(); W(900); ck(len(M.BKP)==1 and M.ACTS[-1]==("delete",[2]),"task deleted, the copies stay")
    pg.locator(".spage .row",has_text="Документы").last.click(); W(600); ck("Перед ремонтом" in pt() and "защищён" in pt(),"snapshots of a folder"); shot("7n_snap"); X("Снять сейчас").click(); W(200); G("Сделать").click(); W(900); ck(len(M.SNAP["Документы"])==3,"a new snapshot"); back(); back(); W(200)
    E("document.querySelectorAll('.lit').length"); ck(not errs,f"no script errors {errs[:3]}")
main(go)
