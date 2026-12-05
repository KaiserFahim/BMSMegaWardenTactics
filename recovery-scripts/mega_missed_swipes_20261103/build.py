from pathlib import Path
import os,subprocess,zipfile,yaml
P=Path(__file__).resolve().parent;R=P.parent
libs=list((R/'test_server/libraries').rglob('*.jar'))+[R/'test_server/plugins/MythicMobs.jar']
cmd=['C:/Program Files/Java/jdk-25.0.2/bin/javac.exe','-proc:none','-encoding','UTF-8','-cp',os.pathsep.join(map(str,libs)),'-d',str(P/'classes')]+[str(P/f) for f in ['BMSMegaWardenTactics.java','TacticsState.java','LeapPath.java','TacticsStateTest.java']]
x=subprocess.run(cmd,capture_output=True);(P/'compile.log').write_bytes(x.stdout+x.stderr);assert x.returncode==0,x.stderr.decode(errors='replace')
x=subprocess.run(['C:/Program Files/Java/jdk-25.0.2/bin/java.exe','-cp',str(P/'classes'),'bms.megatactics.TacticsStateTest'],capture_output=True,text=True);print(x.stdout);assert x.returncode==0,x.stderr
meta={'name':'BMSMegaWardenTactics','version':'1.1.0','main':'bms.megatactics.BMSMegaWardenTactics','api-version':'26.2','depend':['MythicMobs'],'commands':{'megatactics':{'description':'Mega Warden adaptive-combat administration','permission':'bms.megatactics.admin'}},'permissions':{'bms.megatactics.admin':{'default':'op'}}}
config={'enabled':True,'missed_swipes':3,'group_no_damage_seconds':8,'adaptive_cooldown_seconds':12,'maximum_target_distance':48,'leap_interval_seconds':14,'leap_windup_ticks':6,'leap_duration_ticks':24,'leap_height':4}
(P/'config.yml').write_text(yaml.safe_dump(config,sort_keys=False))
with zipfile.ZipFile(P/'BMSMegaWardenTactics-1.0.0.jar','w',zipfile.ZIP_DEFLATED) as z:
 z.writestr('plugin.yml',yaml.safe_dump(meta,sort_keys=False));z.writestr('config.yml',yaml.safe_dump(config,sort_keys=False))
 for f in (P/'classes').rglob('*.class'):
  if f.name!='TacticsStateTest.class':z.write(f,f.relative_to(P/'classes').as_posix())
print('Built plugin; existing Warden phase damage variables are used directly.')
