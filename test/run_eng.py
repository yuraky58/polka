"""Page test of 8.26: Polka in English. Every page, sheet and section of DSM is opened; no text of ours may stay Russian and nothing may stick out. Names of files and what the NAS says are not ours."""
import re
src=open('test/run_six.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_six.py','exec'))
EN=json.load(open('assets/lang/en.json',encoding='utf-8')); OWN=[re.compile('^'+re.sub(r'\\\{\d+\\\}','(.*)',re.escape(f.strip()))+'$',re.S) for k in EN for f in k.split('@@')[0].split('|') if re.search('[а-яё]{3}',re.sub(r'\{\d+\}','',f))]
PAGES="settings disksPage langSheet lookSheet arrangeSheet privPage proxyPage vmPage speedSheet liveSheet addrSheet watchSheet tilesSheet docsSheet aboutSheet backupSheet offlineSheet pairsPage freePage contactsPage cmdsPage loginsPage dupPage linksPage trashPage pastPage pkgPage copiesPage firewallPage arcPage arcAddons arcCopies arcBoots arcCpu arcFans arcHealth arcPerm dockPage camsPage vmPage procPage loadsPage newNote uploadSheet finder dsmHome about power nasSheet rssPage banPage webdavPage".split()
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; S=lambda n:pg.screenshot(path=f"/tmp/s/{n}.png"); left={}; wide={}
    AP["lang"]={"is":"","have":["en"]}; pg.context.route("https://polka.local/dict.js",lambda r:r.fulfill(body="const LANG = 'en', DICT = "+json.dumps(EN,ensure_ascii=False)+";",content_type="text/javascript")); pg.goto("https://polka.local/index.html"); pg.locator(".lrow").first.wait_for()
    def look(where):
        for t in E("""()=>{const o=[],w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);while(w.nextNode()){const n=w.currentNode;if(/[а-яё]/i.test(n.data)&&n.parentElement.getClientRects().length)o.push(n.data.trim())}document.querySelectorAll('[aria-label],[placeholder],[title]').forEach(e=>['aria-label','placeholder','title'].forEach(a=>{const v=e.getAttribute(a);if(v&&/[а-яё]/i.test(v))o.push(v)}));return o}"""):
            if t!="Русский" and not t.startswith(("/home/","2026-")) and any(r.match(t) for r in OWN) and t not in("Фото","Видео","Документы","Дом","Общие папки","Корзина","Список дисков"): left.setdefault(t,where)
        for t in E("""()=>[...document.querySelectorAll('button,h1,h2,h3,.nm,.acts8 span')].filter(e=>{const r=e.getBoundingClientRect(),c=getComputedStyle(e);return r.width&&c.textOverflow!=='ellipsis'&&e.textContent&&(r.right>innerWidth+1&&!e.closest('.chips,.favs,.segs,.nbar,.tbar,.ntools')||c.display!=='inline'&&c.overflowX!=='visible'&&e.scrollWidth>e.clientWidth+2)}).map(e=>e.textContent.slice(0,50))"""): wide.setdefault(t,where)
    look("the way in"); pg.get_by_label("Language").click(); W(300); look("language"); ck(pg.locator(".sh .opt").all_inner_texts()==["Same as system","Русский","English"] and pg.locator('.sh [aria-checked=true]').inner_text()=="Same as system","on the way in the language can be chosen, each named in itself")
    pg.locator(".sh .opt",has_text="Русский").click(); W(200); ck(st["calls"][-1]==("lang",{"is":"ru"}),"the choice goes to the app")
    E("drawLogin('',{url:'https://192.168.1.10:5001',user:'',pass:'',otp:null,keep:true})"); W(300); look("sign-in"); S("en_login"); ck(pg.locator(".lng").count()==1,"the same button when signing in")
    E("native('login',{url:'https://192.168.1.10:5001',user:'yura',pass:'p&ss=ё',otp:'',remember:true,pin:'x'}).then(s=>{setState(s);enter()})"); pg.locator(".dock").wait_for(); W(700); pg.set_viewport_size({"width":360,"height":792})
    for sk in E("Object.keys(SKINS)"):
        E("k=>{closeAll();mem.set('skin',k);theme();tab('nas')}",sk); W(700); look("skin "+sk); S("en_"+sk)
    for t in("files","photos","notes","transfers"): E("t=>{closeAll();tab(t)}",t); W(500); look(t)
    for f in PAGES: E("closeAll();tab('nas')"); E("f=>{(0,eval)('void '+f+'()')}",f); W(280); look(f)
    n=E("DSM.flatMap(g=>g[1]).length")
    for i in range(n): t=E("i=>{closeAll();const x=DSM.flatMap(g=>g[1])[i];openItem(x);return x.t}",i); W(220); look("DSM, "+t); S("en_d%02d"%i)
    ck(n>25 and not left,"nothing of ours in Russian: %s"%left); ck(not wide,"nothing sticks out at 360: %s"%wide); E("closeAll()"); q=lambda s:E("s=>found(s).map(x=>x.t)",s); ck("Recycle Bin" in q("restore deleted") and "Terminal" in q("ssh"),"features are found by English words: %s"%q("restore deleted")); ck(not errs,f"no script errors {errs[:2]}")
main(go)
