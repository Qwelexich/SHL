"""Run one local job at low priority, cooling off at high package temperatures."""
import os,signal,subprocess,sys,time,pathlib
root=pathlib.Path('/sys/class/thermal')
therm=next((x/'temp' for x in root.glob('thermal_zone*') if (x/'type').read_text().strip()=='x86_pkg_temp'),None)
def temperature():
    try:return int(therm.read_text())//1000 if therm else 0
    except (OSError,ValueError):return 0
def gpu_temperature():
    if 'cuda' not in sys.argv:return 0
    try:
        info=subprocess.run(['nvidia-smi','--query-gpu=temperature.gpu','--format=csv,noheader,nounits'],
                            capture_output=True,text=True,timeout=4)
        return max(int(v) for v in info.stdout.split())
    except (OSError,ValueError,subprocess.TimeoutExpired):return 0
os.nice(12)
child=subprocess.Popen(sys.argv[1:])
try:
    while child.poll() is None:
        try:child.wait(timeout=1)
        except subprocess.TimeoutExpired:pass
        if child.poll() is not None:break
        if temperature()>=85 or gpu_temperature()>=78:
            child.send_signal(signal.SIGSTOP)
            print('cooling',temperature(),gpu_temperature(),file=sys.stderr,flush=True)
            while child.poll() is None and (temperature()>79 or gpu_temperature()>73):time.sleep(2)
            child.send_signal(signal.SIGCONT)
finally:
    if child.poll() is None:
        child.send_signal(signal.SIGCONT)
        child.terminate()
        child.wait()
sys.exit(child.returncode)
