/* Watch-list forced updater: checks GitHub on open, waits until idle, then blocks the app until updated. */
(function(){
var C=window.Capacitor;
if(!C||!C.isNativePlatform||!C.isNativePlatform()||typeof APP_VERSION=="undefined")return;
var P=C.Plugins,REPO=window.APP_REPO,cur=+window.APP_VERSION,latest=null,busy=false,box=null,lastCheck=0;
function empty(id){var e=document.getElementById(id);return!e||!e.innerHTML}
function idle(){var a=document.activeElement;return empty("sheet")&&empty("sheet2")&&empty("qp")&&!(window.sel&&sel.size)&&!(a&&/INPUT|TEXTAREA/.test(a.tagName))}
function check(){
  lastCheck=Date.now();
  fetch("https://api.github.com/repos/"+REPO+"/releases/latest",{cache:"no-store"})
    .then(function(r){if(!r.ok)throw new Error("http");return r.json()})
    .then(function(j){
      var n=parseInt(String(j.tag_name).replace(/\D/g,""),10);
      var a=(j.assets||[]).filter(function(x){return/\.apk$/i.test(x.name)})[0];
      if(n>cur&&a){latest={n:n,url:a.browser_download_url};waitIdle()}
    })
    .catch(function(){setTimeout(check,30000)});
}
function waitIdle(){if(box)return;if(!idle()){setTimeout(waitIdle,1500);return}show()}
function st(t,showBtn,pct){
  document.getElementById("us").textContent=t;
  document.getElementById("ug").style.display=showBtn?"block":"none";
  var b=document.getElementById("ub");b.style.display=pct==null?"none":"block";
  if(pct!=null)document.getElementById("uf").style.width=Math.round(pct*100)+"%";
}
function show(){
  box=document.createElement("div");
  box.style.cssText="position:fixed;inset:0;z-index:99999;background:#101220;color:#eceef8;display:flex;flex-direction:column;align-items:center;justify-content:center;padding:32px;text-align:center;font-family:system-ui,sans-serif";
  box.innerHTML='<div style="font-size:24px;font-weight:700">Update available</div>'+
   '<div id="us" style="margin:12px 0 24px;color:#8e93b3;line-height:1.4"></div>'+
   '<div id="ub" style="width:100%;max-width:300px;height:8px;border-radius:9px;background:#1a1d31;overflow:hidden;display:none"><div id="uf" style="height:100%;width:0;background:#7882d0;transition:width .2s"></div></div>'+
   '<button id="ug" style="margin-top:24px;padding:14px 38px;border:1px solid #4b5391;border-radius:16px;background:linear-gradient(135deg,#3b4380,#312B64);color:#fff;font-size:16px;font-weight:600">Update now</button>';
  document.body.appendChild(box);
  document.documentElement.classList.add("lock");
  document.getElementById("ug").onclick=go;
  st("Watch-list v"+latest.n+" is ready. You need to update to keep using the app.",true);
}
function go(){
  if(busy)return;busy=true;
  try{if(typeof save=="function")save()}catch(e){}
  st("Downloading…",false,0);
  var F=P.Filesystem;
  F.addListener("progress",function(p){if(p&&p.contentLength)st("Downloading…",false,p.bytes/p.contentLength)});
  F.downloadFile({url:latest.url,path:"update.apk",directory:"CACHE",progress:true})
    .then(function(r){
      st("Opening the installer…",false,1);
      return P.FileOpener.open({filePath:r.path,contentType:"application/vnd.android.package-archive",openWithDefault:true});
    })
    .then(function(){busy=false;st("Tap Install, then open Watch-list again. If you closed the installer, tap Update now.",true)})
    .catch(function(){
      busy=false;
      if(!navigator.onLine){
        st("No connection. Waiting for internet…",false);
        window.addEventListener("online",function f(){window.removeEventListener("online",f);go()});
      }else st("Something went wrong. Check your connection and try again.",true);
    });
}
window.checkUpdate=function(){
  toast("Checking…");
  fetch("https://api.github.com/repos/"+REPO+"/releases/latest",{cache:"no-store"}).then(function(r){if(!r.ok)throw 0;return r.json()}).then(function(j){
    var n=parseInt(String(j.tag_name).replace(/\D/g,""),10),a=(j.assets||[]).filter(function(x){return/\.apk$/i.test(x.name)})[0];
    if(n>cur&&a){latest={n:n,url:a.browser_download_url};if(!box)show()}else toast("You’re up to date (v"+cur+")");
  }).catch(function(){toast("Couldn’t check. Try again later.")});
};
window.addEventListener("online",function(){if(!latest&&Date.now()-lastCheck>5000)check()});
document.addEventListener("visibilitychange",function(){if(!document.hidden&&!latest&&Date.now()-lastCheck>300000)check()});
check();
})();
