from pathlib import Path
import subprocess,shutil,os,time,sys
proj=Path(__file__).resolve().parents[1]
q=proj/'build/optional-qa'
work=proj.parent
java=Path(os.environ['JAVA_HOME'])/'bin/java.exe'
args=(work/'exact/libraries/net/neoforged/neoforge/21.1.267/win_args.txt').resolve()
def wait(p,log,marker,t):
    for _ in range(t):
        body=log.read_text(encoding='utf8',errors='replace')
        if marker in body:return
        if p.poll() is not None or 'Exception in server tick loop' in body or 'Preparing crash report' in body:raise RuntimeError(str(log))
        time.sleep(1)
    raise TimeoutError(str(log))
def run(mode,port):
    s=q/(mode+'-server');c=q/(mode+'-client')
    if not (s/'libraries').exists():
        s.mkdir(parents=True,exist_ok=True)
        subprocess.run(['powershell','-NoProfile','-Command',"New-Item -ItemType Junction -Path 'libraries' -Target '"+str(work/'exact/libraries')+"' | Out-Null"],check=True,cwd=s)
    for side in (s,c):
        mods=side/'mods';mods.mkdir(parents=True,exist_ok=True)
        jars=[*list((proj/'build/libs').glob('visceral-block*.jar')),proj/'build/libs/optional-qa.jar']
        if mode=='tacz':jars+=list((work/'exact/mods').glob('*tacz-neoforge*.jar'))
        if mode=='full':jars += [z for z in (work/'exact/mods').glob('*.jar') if not z.name.startswith(('visceral-block-', 'perforation-probe'))]
        for z in jars:shutil.copyfile(z,mods/z.name)
    shutil.copyfile(work/'exact/eula.txt',s/'eula.txt')
    (s/'server.properties').write_text(f'online-mode=false\nserver-ip=127.0.0.1\nserver-port={port}\nspawn-protection=0\nview-distance=3\nsimulation-distance=3\nlevel-type=minecraft:flat\n')
    arg=(work/'client/test-args.txt').read_text(encoding='mbcs').replace((work/'client').as_posix(),c.as_posix()).replace('127.0.0.1:42587','127.0.0.1:'+str(port))
    (c/'args.txt').write_text(arg,encoding='mbcs')
    (c/'options.txt').write_text('onboardAccessibility:false\n',encoding='utf8')
    sl=s/'trial.log';cl=c/'trial.log'
    with sl.open('wb') as out:
        p=subprocess.Popen([java,'-XX:ActiveProcessorCount=4','-Xmx2G','@'+str(args),'nogui'],cwd=s,stdout=out,stderr=subprocess.STDOUT,stdin=subprocess.PIPE,creationflags=subprocess.CREATE_NO_WINDOW)
        try:
            wait(p,sl,'OPTIONAL_SERVER_OK',145)
            print(mode,'server OK',flush=True)
            with cl.open('wb') as out2:
                cc=subprocess.Popen([java,'@args.txt'],cwd=c,stdout=out2,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
                try:
                    wait(cc,cl,'OPTIONAL_CLIENT_OK',155)
                    cc.wait(timeout=35)
                    assert cc.returncode==0
                    print(mode,'client OK',flush=True)
                finally:
                    if cc.poll() is None:cc.kill();cc.wait()
        finally:
            if p.poll() is None:
                p.stdin.write(b'stop\n');p.stdin.flush()
                try:p.wait(timeout=45)
                except subprocess.TimeoutExpired:p.kill();p.wait()
for m in sys.argv[1:]:
    run(m,{'solo':42592,'tacz':42593,'full':42594}[m])
