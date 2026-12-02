// Public page metadata only; never accept signed playback/CDN URLs.
function officialPage(raw) {
  try {
    const u=new URL(raw,'https://go3.lt');
    if(u.origin!=='https://go3.lt' || u.username || u.password) return null;
    if(!/^\/(?:lt\/)?(?:watch|live_tv)\/[^/]+,(?:live|programme|vod|episode)-\d+(?:\/[^/]+,programme-\d+)?$/.test(u.pathname)) return null;
    return u.origin+u.pathname;
  } catch{return null;}
}
function browserWatchUrl(raw) {
  try {
    const url = new URL(raw);
    if (url.search || url.hash || !officialPage(url.href)) return null;
    // The metadata's /lt canonical prefix is not routed by the Go3 website.
    url.pathname = url.pathname.replace(/^\/lt\//, '/');
    return url;
  } catch {
    return null;
  }
}
function artwork(raw) {
  try {const u=new URL(raw); if(u.origin!=='https://static3.go3.tv' || !u.pathname.startsWith('/scale/go3/'))return null;
    const allowed=new Set(['dsth','dstw','srcmode','quality','type','srcx','srcy','srcw','srch']);
    if([...u.searchParams.keys()].some(k=>!allowed.has(k)))return null;
    u.hash='';return u.href;
  }catch{return null;}
}
function event(row) {
  const url=officialPage(row.url);
  if(!url)return null;
  const programme=url.match(/,programme-(\d+)/)?.[1];
  if(!programme)return null; // Excludes channel/footer links.
  const title=String(row.name||'').replace(/[\u0000-\u001f]/g,' ').trim().slice(0,300);
  if(!title)return null;
  const label=String(row.label||'');
  const state=/GREITAI|UPCOMING/i.test(label)?'upcoming':/ARCHYVAS|ARCHIVE/i.test(label)?'replay':/TIESIOGIAI|LIVE/i.test(label)?'live':'listed';
  return {id:'go3:programme:'+programme,title,url,artwork:artwork(row.artwork),state,scheduleLabel:label.replace(/[\u0000-\u001f]/g,' ').trim().slice(0,500)};
}
// Lineups belong to sport: a live channel or a programme on it, never a film or an episode.
function showsLineups(raw) {
  try {
    const u=new URL(raw);
    return u.origin==='https://go3.lt' && /,(?:live|programme)-\d+(?:\/|$)/.test(u.pathname) && !/,(?:vod|episode)-\d+/.test(u.pathname);
  } catch { return false; }
}
// True when a window Nuvio opened to play something steps from Go3's player to another Go3
// page (the player's Back), so the helper can return to Nuvio instead. A sign-in or account
// page is never treated as Back, nor is a page on another host.
function leavesPlayer(fromRaw,toRaw) {
  try {
    const from=new URL(fromRaw),to=new URL(toRaw);
    if(from.origin!=='https://go3.lt'||to.origin!=='https://go3.lt')return false;
    const watching=p=>/(?:^|\/)watch\//.test(p);
    if(!watching(from.pathname)||watching(to.pathname))return false;
    return !/login|signin|sign-in|prisijung|auth|regist|subscri|prenumer|account|paskyr/i.test(to.pathname);
  } catch {return false;}
}
module.exports={officialPage,artwork,event,browserWatchUrl,showsLineups,leavesPlayer};
