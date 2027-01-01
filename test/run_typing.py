"""Page test of 8.36: typing straight into the terminal, with a real bash behind the page and a keyboard that behaves as those of phones do."""
import os,pty,threading,time,fcntl,termios,struct,subprocess
print(subprocess.run(["node","test/keys.js"],capture_output=True,text=True).stdout.strip())
src=open('test/run_new.py',encoding='utf-8').read(); exec(compile(src[:src.index('def go(pg')],'run_new.py','exec'))
real8=handle; PT={"fd":None,"out":b""}; SENT=[]; KB=[]; CLIP=[""]
def handle(page,m,a):
    if m=="ssh":
        pid,fd=pty.fork()
        if pid==0: os.environ.update(PS1="$ ",TERM="xterm-256color",LANG="C.UTF-8",LC_ALL="C.UTF-8",HISTFILE="/dev/null"); os.execvp("bash",["bash","--norc","--noprofile"])
        fcntl.ioctl(fd,termios.TIOCSWINSZ,struct.pack("HHHH",a["rows"],a["cols"],0,0)); PT["fd"]=fd
        def pump():
            while True:
                try: b=os.read(fd,4096)
                except OSError: break
                if not b: break
                PT["out"]+=b
        threading.Thread(target=pump,daemon=True).start(); return {}
    if m=="ttyIn": SENT.append(a["s"]); os.write(PT["fd"],a["s"].encode()); return None
    if m=="ttySize": fcntl.ioctl(PT["fd"],termios.TIOCSWINSZ,struct.pack("HHHH",a["rows"],a["cols"],0,0)); return None
    if m=="kbd": KB.append(a["on"]); return None
    if m=="paste": return CLIP[0]
    return real8(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    login(pg); E=pg.evaluate; S=lambda n:pg.screenshot(path="/tmp/s/%s.png"%n); pg.set_viewport_size({"width":360,"height":790}); c=pg.context.new_cdp_session(pg)
    def go_on(ms=250):
        for _ in range(max(1,ms//50)):
            W(50)
            if PT["out"]: o=PT["out"]; PT["out"]=b""; ev("tty",o.decode("utf-8","replace"))
        W(30)
    line=lambda:(go_on(),E("(b=>b.getLine(b.baseY+b.cursorY).translateToString(true))(T.term.buffer.active)"))[1]; col=lambda:E("T.term.buffer.active.cursorX"); scr=lambda:(go_on(400),E("(b=>{let s='';for(let i=0;i<b.length;i++)s+=b.getLine(i).translateToString(true)+'\\n';return s.trim()})(T.term.buffer.active)"))[1]
    word=lambda s:c.send("Input.imeSetComposition",{"text":s,"selectionStart":len(s),"selectionEnd":len(s)}); done=lambda s:c.send("Input.insertText",{"text":s}); K=pg.keyboard
    E("void openTerminal(null,'secret1')"); W(900); ck(line()=="$" or line().startswith("$"),"bash answers: %r"%line()); ck(E("document.activeElement===T.input") and KB[-1] is True,"the cursor waits and the keyboard is called"); ck(pg.locator(".tin").count()==0 and pg.locator(".tpage input").count()==0,"no separate line for a command")
    K.type("echo helo"); ck(line()=="$ echo helo","letters stand in the terminal at once: %r"%line()); S("ty1"); K.press("Backspace"); K.type("lo"); ck(line()=="$ echo hello","mended"); K.press("ArrowLeft"); K.press("ArrowLeft"); K.type("X"); ck(line()=="$ echo helXlo" and col()==11,"typed in the middle: %r %d"%(line(),col())); K.press("Backspace"); K.press("Home"); K.type("#"); ck(line()=="$ #echo hello","and at the start"); K.press("Delete"); go_on(); K.press("Control+c"); go_on()
    SENT.clear(); K.type("abcdefghijklmnopqrstuvwxyz0123456789",delay=0); ck(line()=="$ abcdefghijklmnopqrstuvwxyz0123456789","fast typing keeps its order, in %d portions"%len(SENT)); K.press("Control+u")
    # as Gboard does it: a word grows, is replaced, a space follows
    word("ech"); word("echo"); done("echo"); K.type(" "); word("prvet"); ck(line()=="$ echo prvet","a word that is not finished is seen too"); word("привет"); done("привет"); ck(line()=="$ echo привет","the keyboard mends the whole word: %r"%line()); K.press("Enter"); ck("\nпривет" in scr(),"and it runs")
    K.type("ls -la /tmp"); go_on(); E("T.input.setSelectionRange(T.input.selectionStart-4,T.input.selectionStart-4)"); W(150); K.type("/"); ck(line()=="$ ls -la //tmp","a finger along the space bar moves the cursor: %r"%line()); K.press("Control+c"); go_on()
    # what was not typed here: history, deleting beyond
    K.press("ArrowUp"); K.press("ArrowUp") if "привет" not in line() else None; ck("привет" in line(),"history of the shell: %r"%line()); [K.press("Backspace") for _ in range(6)]; K.type("one"); ck(line().endswith("echo one"),"a line from the history is edited: %r"%line()); [K.press("Backspace") for _ in range(90)]; ck(line().strip()=="$","deleting goes on for as long as one holds"); K.type("ok"); ck(line()=="$ ok","and typing after it"); K.press("Control+u")
    # the row of keys
    B("Ctrl и следующая буква").click(); ck(B("Ctrl и следующая буква").get_attribute("aria-pressed")=="true","Ctrl waits for a letter"); K.type("zz") ; ck(line().endswith("z") and "zz" not in line() and B("Ctrl и следующая буква").get_attribute("aria-pressed")=="false","one letter only: %r"%line()); K.press("Control+u"); K.type("cd /us"); B("Tab").click(); ck(line()=="$ cd /usr/","Tab completes: %r"%line()); B("Влево").click(); B("Влево").click(); K.type("X"); ck(line()=="$ cd /usXr/","arrows of the row: %r"%line()); B("Ctrl+C").click(); ck(E("document.activeElement===T.input"),"the keyboard stays")
    # commands and pasting
    go_on(); K.type("unfinished"); go_on(); pg.locator(".tkeys.quick button").first.click(); ck(line()=="$ df -h","a ready command takes the place of what was begun: %r"%line()); K.press("Control+u"); CLIP[0]="echo a b\n"; B("Вставить").click(); ck(line()=="$ echo a b","pasted, Enter is left to the person: %r"%line()); K.press("Control+u"); K.type("bind 'set enable-bracketed-paste off'"); K.press("Enter"); go_on(400); CLIP[0]="echo 1\necho 2\x1b[201~\n"; n=len(SENT); B("Вставить").click(); W(300); ck("Вставить строк: 2" in pg.locator(".sh").last.inner_text() and len(SENT)==n,"several lines are asked about"); S("ty2"); pg.locator(".sh .btn.del").click(); W(200); ck("\x1b[201~" not in "".join(SENT[n:]) and "echo 1\recho 2" in "".join(SENT[n:]),"nothing hidden goes along"); K.press("Enter"); K.type("bind 'set enable-bracketed-paste on'"); K.press("Enter"); go_on(500); n=len(SENT); B("Вставить").click(); W(300); ck(pg.locator(".sh").count()==0 and "\x1b[200~" in "".join(SENT[n:]),"a shell that knows pasting is not asked for"); K.press("Control+c"); go_on()
    # full screen programs
    K.type("seq 200 | less"); K.press("Enter"); go_on(500); ck(E("T.term.buffer.active.type")=="alternate","less opens"); B("PgDn").click(); t=scr(); ck(not t.startswith("1\n"),"PgDn turns its page"); K.type("q"); go_on(300); ck(E("T.term.buffer.active.type")=="normal","a letter works in it")
    # a password is not seen and not kept
    K.type("read -s -p 'Password: ' P; echo; echo len=${#P}"); K.press("Enter"); go_on(400); K.type("secret1"); go_on(); ck("secret1" not in scr(),"a password does not show"); K.press("Enter"); ck("len=7" in scr() and "secret1" not in E("T.input.value"),"it arrives, and the field forgets it")
    # a finger moves the lines by pixels, not by whole lines
    K.type("clear; for i in $(seq 300); do printf 'line %04d \\033[32mgreen\\033[0m\\n' $i; done"); K.press("Enter"); go_on(1200); E("T.input.blur()"); W(300); b=E("(()=>{const r=T.box.getBoundingClientRect();return [r.left+r.width/2,r.top+40,r.height]})()")
    E("""window.GLD=[];window.GLDt=()=>{const s=T.box.querySelector('.xterm-screen'),r=s.querySelector('.xterm-rows'),n=+(/line (\\d+)/.exec(r.children[3].textContent)||[])[1],b=r.children[3].getBoundingClientRect(),g=s.querySelector('.tghost');GLD.push([performance.now(),b.top-n*b.height,g&&!g.hidden?g.textContent.trim():'',(/line (\\d+)/.exec(r.children[0].textContent)||[])[1],g&&!g.hidden?g.children.length:0]);window.GLDr=requestAnimationFrame(GLDt)};GLDt()""")
    t=lambda k,y:c.send("Input.dispatchTouchEvent",dict(type=k,touchPoints=[] if k=="touchEnd" else [dict(x=b[0],y=y)])); y=b[1]; t("touchStart",y)
    for k in range(60): y+=4; t("touchMove",y); W(8)
    W(120); d=E("GLD.slice()"); steps=[round(q[1]-p[1],1) for p,q in zip(d,d[1:])]; moved=[x for x in steps if abs(x)>.2]; S("glide"); gh=[x for x in d if x[2]]
    ck(len(moved)>15 and all(x>0 for x in moved) and max(moved)<30 and 200<sum(moved)<242,"the text follows the finger by pixels: frames %d, steps %s, whole way %.0f"%(len(moved),moved[:14],sum(moved))); ck(bool(gh) and all(int(x[2][5:9])==int(x[3])-1 for x in gh) and gh[-1][4]>1,"and the line that comes in from above is there, in its colours: %s"%gh[len(gh)//2][2:] if gh else "no line from above")
    t("touchEnd",y); W(400); ck(E("T.box.querySelector('.xterm-screen').style.transform")=="" and E("T.box.querySelector('.tghost').hidden"),"it stops on a whole line, and the added one goes"); y=b[1]+20; t("touchStart",y)
    for k in range(10): y+=24; t("touchMove",y); W(8)
    E("GLD=[]"); t("touchEnd",y); W(1600); d=E("GLD.slice()"); moved=[round(q[1]-p[1],1) for p,q in zip(d,d[1:]) if abs(p[1]-q[1])>.05]; ck(len(moved)>20 and sum(moved)>100 and min(moved[:-12])>0,"a flick goes on by itself and slows down: %d frames, %s"%(len(moved),moved[::6]))
    for _ in range(25):
        y=b[1]; t("touchStart",y); [t("touchMove",y+40*k) for k in range(1,9)]; t("touchEnd",y+320); W(250)
    W(900); ck(E("T.term.buffer.active.viewportY")==0 and E("T.box.querySelector('.xterm-screen').style.transform")=="","at the very top there is nothing to show above"); E("cancelAnimationFrame(GLDr)"); pg.locator(".tdown").click(); W(200); ck(E("T.term.buffer.active.viewportY===T.term.buffer.active.baseY"),"back to the last line"); E("T.focus()"); W(100)
    # touching the terminal
    E("T.input.blur()"); W(50); n=len(KB); pg.locator(".tbox").click(position={"x":100,"y":100}); W(150); ck(E("document.activeElement===T.input") and len(KB)>n,"a touch brings the keyboard"); K.type("tail"); ck(line().endswith("tail"),"and typing goes on"); S("ty3"); E("T.close()"); W(150); ck(KB[-1] is False,"closed: the keyboard goes away"); ck(not errs,f"no script errors {errs[:2]}")
main(go)
