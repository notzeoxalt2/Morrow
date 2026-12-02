"""Silently decode a few frames with Morrow's bundled libmpv (no window/audio)."""
import ctypes as c, json, os, sys, time, re
library_path, url = sys.argv[1:3]
audio_language = sys.argv[3] if len(sys.argv) > 3 else ''
os.add_dll_directory(os.path.dirname(library_path))
lib=c.CDLL(library_path)
lib.mpv_create.restype=c.c_void_p
lib.mpv_set_option_string.argtypes=[c.c_void_p,c.c_char_p,c.c_char_p]
lib.mpv_initialize.argtypes=[c.c_void_p]
lib.mpv_request_log_messages.argtypes=[c.c_void_p,c.c_char_p]
class LogMessage(c.Structure):
    _fields_=[("prefix",c.c_char_p),("level",c.c_char_p),("text",c.c_char_p)]
lib.mpv_command.argtypes=[c.c_void_p,c.POINTER(c.c_char_p)]
lib.mpv_get_property.argtypes=[c.c_void_p,c.c_char_p,c.c_int,c.c_void_p]
lib.mpv_get_property.restype=c.c_int
lib.mpv_free.argtypes=[c.c_void_p]
lib.mpv_terminate_destroy.argtypes=[c.c_void_p]
class Event(c.Structure):
    _fields_=[('event_id',c.c_int),('error',c.c_int),('userdata',c.c_ulonglong),('data',c.c_void_p)]
lib.mpv_wait_event.argtypes=[c.c_void_p,c.c_double]
lib.mpv_wait_event.restype=c.POINTER(Event)
h=lib.mpv_create()
result={'decoded':False,'width':0,'height':0,'diagnostics':[]}
try:
    for key,value in {'vo':'null','ao':'null','mute':'yes','hwdec':'no','terminal':'no','really-quiet':'no','network-timeout':'15','frames':'8','cache':'no'}.items():
        lib.mpv_set_option_string(h,key.encode(),value.encode())
    if audio_language:
        # Ask libmpv to prefer the requested track (for example, "hin,hi").
        lib.mpv_set_option_string(h,b'alang',audio_language.encode())
    if os.environ.get('MORROW_LAVF_COMPAT')=='1':
        lib.mpv_set_option_string(h,b'demuxer-lavf-o',b'allowed_extensions=ALL,extension_picky=0')
    lib.mpv_request_log_messages(h,b'warn')
    if lib.mpv_initialize(h)<0: raise RuntimeError('libmpv initialization failed')
    args=(c.c_char_p*4)(b'loadfile',url.encode(),b'replace',None)
    if lib.mpv_command(h,args)<0: raise RuntimeError('libmpv load failed')
    deadline=time.monotonic()+35
    while time.monotonic()<deadline:
        event=lib.mpv_wait_event(h,0.2).contents
        if event.event_id==2 and len(result["diagnostics"])<8:
            message=c.cast(event.data,c.POINTER(LogMessage)).contents.text.decode("utf-8",errors="replace")
            result["diagnostics"].append(re.sub(r"https?://[^\s]+", "[media URL]",message).strip())
        for key in ('width','height'):
            number=c.c_longlong()
            if lib.mpv_get_property(h,('video-params/'+('w' if key=='width' else 'h')).encode(),4,c.byref(number))>=0: result[key]=number.value
        position=c.c_double()
        if lib.mpv_get_property(h,b'time-pos',5,c.byref(position))>=0 and position.value>0 and result['width']>0:
            result['decoded']=True
            result['position']=round(position.value,3)
            break
        if event.event_id==7:
            result['endOfFile']=True
            break
finally:
    if audio_language:
        tracks=[]
        lib.mpv_get_property_string.argtypes=[c.c_void_p,c.c_char_p]
        lib.mpv_get_property_string.restype=c.c_void_p
        for index in range(32):
            def get_string(name):
                pointer=lib.mpv_get_property_string(h,name.encode())
                if not pointer: return ''
                try: return c.string_at(pointer).decode('utf-8',errors='replace')
                finally: lib.mpv_free(pointer)
            track_type=get_string(f'track-list/{index}/type')
            if not track_type: break
            if track_type!='audio': continue
            language=get_string(f'track-list/{index}/lang')
            selected=c.c_int()
            chosen=lib.mpv_get_property(h,f'track-list/{index}/selected'.encode(),3,c.byref(selected))>=0 and selected.value!=0
            tracks.append({'language':language,'selected':chosen})
        result['audioTracks']=tracks
        result['selectedAudioLanguage']=next((track['language'] for track in tracks if track['selected']),None)
    lib.mpv_terminate_destroy(h)
print(json.dumps(result))
sys.exit(0 if result['decoded'] else 1)
