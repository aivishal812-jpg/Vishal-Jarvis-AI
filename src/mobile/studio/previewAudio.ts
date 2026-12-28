/**
 * Preview audio lifecycle for Studio games/apps running in an iframe.
 *
 * A made game can keep sounding after the user leaves the preview (closes
 * Studio, switches to Code, or backgrounds the app) because nothing suspends
 * the iframe's AudioContexts / Tone transport / <audio>/<video> elements.
 * This shim is injected into the preview document BEFORE any user code runs:
 * it registries every AudioContext and media element the game creates, and
 * suspends them all on a `jarvis-preview-suspend` postMessage from the parent
 * (JarvisCanvas), resuming exactly what was playing on
 * `jarvis-preview-resume`. It also self-suspends on pagehide /
 * visibilitychange-hidden inside the iframe as a backstop.
 *
 * Keep the shim JS in sync with the native copy in
 * MainActivity.buildSandboxedPreviewDoc (staged previews get it from there;
 * srcdoc fallback previews get it via injectPreviewAudioShim below).
 */

/** postMessage type the parent sends to silence a preview iframe. */
export const PREVIEW_SUSPEND_MESSAGE = 'jarvis-preview-suspend';
/** postMessage type the parent sends to restore a suspended preview iframe. */
export const PREVIEW_RESUME_MESSAGE = 'jarvis-preview-resume';
/** Marker making injectPreviewAudioShim idempotent. */
export const PREVIEW_AUDIO_SHIM_MARKER = '<!--jarvis-preview-audio-shim-->';

/**
 * Shim script body (no <script> tags). Plain ES5-ish JS so it runs in any
 * WebView; must never contain the literal closing-script sequence.
 */
export const PREVIEW_AUDIO_SHIM_JS = `(function(){
if(window.__jarvisPreviewAudioShim)return;
window.__jarvisPreviewAudioShim=true;
var contexts=[],media=[],wasPlaying=[],toneWasPlaying=false,suspended=false;
function swallow(p){try{if(p&&typeof p.catch==='function')p.catch(function(){});}catch(_){}}
function trackCtx(c){
  if(!c)return c;
  if(contexts.indexOf(c)<0)contexts.push(c);
  if(suspended&&c.state==='running'){try{swallow(c.suspend());}catch(_){}}
  return c;
}
function wrapCtx(name){
  var Orig=window[name];
  if(!Orig||Orig.__jarvisWrapped)return;
  function Wrapped(){
    var ctx;
    if(typeof Reflect!=='undefined'&&Reflect.construct){
      ctx=Reflect.construct(Orig,Array.prototype.slice.call(arguments));
    }else if(arguments.length){
      ctx=new Orig(arguments[0]);
    }else{
      ctx=new Orig();
    }
    return trackCtx(ctx);
  }
  Wrapped.prototype=Orig.prototype;
  try{Object.setPrototypeOf(Wrapped,Orig);}catch(_){}
  Wrapped.__jarvisWrapped=true;
  Wrapped.__jarvisOriginal=Orig;
  try{window[name]=Wrapped;}catch(_){}
}
wrapCtx('AudioContext');
wrapCtx('webkitAudioContext');
try{
  var origPlay=HTMLMediaElement.prototype.play;
  if(origPlay&&!origPlay.__jarvisWrapped){
    var patchedPlay=function(){
      if(media.indexOf(this)<0)media.push(this);
      if(suspended){
        if(wasPlaying.indexOf(this)<0)wasPlaying.push(this);
        return typeof Promise!=='undefined'?Promise.resolve():undefined;
      }
      return origPlay.apply(this,arguments);
    };
    patchedPlay.__jarvisWrapped=true;
    HTMLMediaElement.prototype.play=patchedPlay;
  }
}catch(_){}
function collectMedia(){
  try{
    var els=document.querySelectorAll('audio,video');
    for(var i=0;i<els.length;i++){if(media.indexOf(els[i])<0)media.push(els[i]);}
  }catch(_){}
}
function toneTransport(){
  try{
    var T=window.Tone;
    if(!T)return null;
    if(typeof T.getTransport==='function')return T.getTransport();
    return T.Transport||null;
  }catch(_){return null;}
}
function trackToneContext(){
  try{
    var T=window.Tone;
    if(!T)return;
    var tc=typeof T.getContext==='function'?T.getContext():T.context;
    var raw=tc&&(tc.rawContext||tc._context||tc);
    if(raw&&typeof raw.suspend==='function')trackCtx(raw);
  }catch(_){}
}
function suspend(){
  collectMedia();
  var i,m;
  for(i=0;i<media.length;i++){
    m=media[i];
    try{
      if(!m.paused&&!m.ended&&wasPlaying.indexOf(m)<0)wasPlaying.push(m);
      if(!m.paused)m.pause();
    }catch(_){}
  }
  var tr=toneTransport();
  if(tr){
    try{
      if(tr.state==='started'){toneWasPlaying=true;tr.pause();}
    }catch(_){}
  }
  trackToneContext();
  suspended=true;
  for(i=0;i<contexts.length;i++){
    try{
      if(contexts[i].state==='running')swallow(contexts[i].suspend());
    }catch(_){}
  }
  try{if(window.speechSynthesis)window.speechSynthesis.cancel();}catch(_){}
}
function resume(){
  if(!suspended)return;
  suspended=false;
  var i;
  for(i=0;i<contexts.length;i++){
    try{
      if(contexts[i].state==='suspended')swallow(contexts[i].resume());
    }catch(_){}
  }
  var tr=toneTransport();
  if(tr&&toneWasPlaying){
    toneWasPlaying=false;
    try{tr.start();}catch(_){}
  }
  var toPlay=wasPlaying;
  wasPlaying=[];
  for(i=0;i<toPlay.length;i++){
    try{swallow(toPlay[i].play());}catch(_){}
  }
}
window.addEventListener('message',function(e){
  var d=e&&e.data;
  if(!d)return;
  var type=typeof d==='string'?d:d.type;
  if(type==='${PREVIEW_SUSPEND_MESSAGE}')suspend();
  else if(type==='${PREVIEW_RESUME_MESSAGE}')resume();
  else if(type==='jarvis-preview-capture')capture(e.data&&e.data.id);
});
function capture(id){
  try{
    var c=document.querySelector('canvas');
    if(!c||!c.width){parent.postMessage({type:'jarvis-preview-capture-result',id:id,width:0,height:0,data:[]},'*');return;}
    var w=Math.min(160,c.width),h=Math.max(1,Math.round(c.height*w/c.width));
    var t=document.createElement('canvas');t.width=w;t.height=h;
    var x=t.getContext('2d');x.drawImage(c,0,0,w,h);
    var d=x.getImageData(0,0,w,h);
    parent.postMessage({type:'jarvis-preview-capture-result',id:id,width:w,height:h,data:Array.from(d.data)},'*');
  }catch(err){
    try{parent.postMessage({type:'jarvis-preview-capture-result',id:id,width:0,height:0,data:[]},'*');}catch(_){}
  }
}
window.addEventListener('pagehide',suspend);
document.addEventListener('visibilitychange',function(){
  if(document.hidden||document.visibilityState==='hidden')suspend();
});
})();`;

/** Full <script> tag (with idempotence marker) for injection into a preview doc. */
export const PREVIEW_AUDIO_SHIM_TAG =
  `${PREVIEW_AUDIO_SHIM_MARKER}<script>${PREVIEW_AUDIO_SHIM_JS}</script>`;

/**
 * Injects the preview-audio shim into an HTML document, right after the
 * opening <head...> tag so it wraps AudioContext before any user script runs.
 * Documents without a <head> get it prepended. Idempotent: a document that
 * already carries the marker is returned unchanged.
 */
export function injectPreviewAudioShim(html: string): string {
  const doc = String(html ?? '');
  if (doc.includes(PREVIEW_AUDIO_SHIM_MARKER)) return doc;
  const head = /<head\b[^>]*>/i.exec(doc);
  if (head) {
    const at = head.index + head[0].length;
    return doc.slice(0, at) + PREVIEW_AUDIO_SHIM_TAG + doc.slice(at);
  }
  return PREVIEW_AUDIO_SHIM_TAG + doc;
}
