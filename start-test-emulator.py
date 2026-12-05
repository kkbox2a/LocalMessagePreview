from pathlib import Path
import os, subprocess,argparse
parser=argparse.ArgumentParser();parser.add_argument('--api',choices=['35','37'],default='35');args=parser.parse_args()
root=Path(__file__).resolve().parent
home=root/'tools/avd';home.mkdir(exist_ok=True)
name='LocalPreview' if args.api=='35' else 'LocalPreview37';port='5582' if args.api=='35' else '5584'
data=home/(name+'.avd');data.mkdir(exist_ok=True)
image=root/('tools/system-image/x86_64' if args.api=='35' else 'tools/system-image-37/x86_64')
(home/(name+'.ini')).write_text('avd.ini.encoding=UTF-8\npath='+str(data)+'\ntarget=android-'+args.api+'\n',encoding='utf-8')
(data/'config.ini').write_text('''avd.ini.encoding=UTF-8
abi.type=x86_64
hw.cpu.arch=x86_64
hw.cpu.ncore=2
hw.ramSize=2048
hw.lcd.width=1080
hw.lcd.height=1920
hw.lcd.density=420
hw.gpu.enabled=yes
hw.gpu.mode=swiftshader_indirect
hw.keyboard=yes
disk.dataPartition.size=2G
showDeviceFrame=no
skin.name=1080x1920
tag.id=default
image.sysdir.1='''+str(image).replace('\\','/')+'\n',encoding='utf-8')
(root/'tools/emulator-home').mkdir(exist_ok=True)
env=os.environ.copy();env['ANDROID_AVD_HOME']=str(home);env['ANDROID_EMULATOR_HOME']=str(root/'tools/emulator-home');env['ANDROID_SDK_ROOT']=str(root/'tools');
log=open(root/('build/emulator-'+args.api+'.log'),'w')
p=subprocess.Popen([str(root/'tools/emulator/emulator/emulator.exe'),'-avd',name,'-port',port,'-no-window','-no-audio','-no-snapshot','-no-boot-anim','-gpu','swiftshader_indirect','-sysdir',str(image)],cwd=root,env=env,stdout=log,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
print('Started dedicated emulator PID',p.pid,'serial emulator-'+port)
