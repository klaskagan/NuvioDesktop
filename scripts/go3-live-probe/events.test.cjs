const {test}=require('node:test');const a=require('node:assert/strict');const {event,officialPage,artwork,browserWatchUrl,showsLineups,leavesPlayer}=require('./events.cjs');
test('programme identity and exact destination survive normalization',()=>{
 const x=event({url:'/live_tv/go3,live-10267383/vienna,programme-12669382?tracking=x',name:'Vienna',label:'TIESIOGIAI'});
 a.equal(x.id,'go3:programme:12669382');a.equal(x.state,'live');a.equal(x.url,'https://go3.lt/live_tv/go3,live-10267383/vienna,programme-12669382');
 a.equal(event({url:'/live_tv/go3,live-10267383',name:'Footer'}),null);
});
test('reject hostile origins and secret-bearing artwork',()=>{
 a.equal(officialPage('https://evil.example/watch/x,live-1'),null);
 a.equal(artwork('https://static3.go3.tv/scale/go3/a?token=SECRET'),null);
 a.equal(artwork('https://evil.example/poster.jpg'),null);
});
test('upcoming takes precedence over a live channel label',()=>{
 a.equal(event({url:'/live_tv/x,live-1/a,programme-2',name:'A',label:'GREITAI LIVE'}).state,'upcoming');
});

test('Champions League uses its official competition category rather than live-only listings',()=>{
 const {SOURCES}=require('./event-catalog.cjs');
 a.equal(SOURCES.ucl,'https://go3.lt/categories/uefachampionsleague,category-6886205');
 a.notEqual(SOURCES.ucl,SOURCES.live);
});


test('browser watch maps metadata canonical paths onto the Go3 website route', () => {
 const path = '/live_tv/go3-sport-1,live-4296024/laliga-valencia---real-madrid,programme-12705179';
 a.equal(browserWatchUrl('https://go3.lt/lt' + path).href, 'https://go3.lt' + path);
 a.equal(browserWatchUrl('https://go3.lt' + path).href, 'https://go3.lt' + path);
 a.equal(browserWatchUrl('https://go3.lt/lt' + path + '?token=private'), null);
 a.equal(browserWatchUrl('https://go3.lt/lt' + path + '#fragment'), null);
 a.equal(browserWatchUrl('https://example.com/lt' + path), null);
 a.equal(browserWatchUrl('https://user@go3.lt/lt' + path), null);
});

test('films and episodes open on their Go3 watch pages', () => {
 a.equal(browserWatchUrl('https://go3.lt/watch/helovinas,vod-1021233').href, 'https://go3.lt/watch/helovinas,vod-1021233');
 a.equal(browserWatchUrl('https://go3.lt/watch/serija-1,episode-7373394').href, 'https://go3.lt/watch/serija-1,episode-7373394');
 a.equal(browserWatchUrl('https://go3.lt/watch/serija-1,episode-7373394?token=private'), null);
 a.equal(browserWatchUrl('https://go3.lt/watch/serija-1,episode-x'), null);
});

test('lineups are offered for sport only, never for films or episodes', () => {
 a.equal(showsLineups('https://go3.lt/live_tv/go3-sport-1,live-4296024/laliga-valencia---real-madrid,programme-12705179'), true);
 a.equal(showsLineups('https://go3.lt/live_tv/go3-sport-1,live-4296024'), true);
 a.equal(showsLineups('https://go3.lt/watch/helovinas,vod-1021233'), false);
 a.equal(showsLineups('https://go3.lt/watch/serija-1,episode-7373394'), false);
 a.equal(showsLineups('https://go3.lt/movies/helovinas,vod-1021233'), false);
 a.equal(showsLineups('https://example.com/live_tv/x,live-1'), false);
});

test('Back from a Go3 player page returns to Nuvio, sign-in pages do not', () => {
 const film='https://go3.lt/watch/helovinas,vod-1021233';
 a.equal(leavesPlayer(film,'https://go3.lt/movies/helovinas,vod-1021233'), true);
 a.equal(leavesPlayer(film,'https://go3.lt/'), true);
 a.equal(leavesPlayer('https://go3.lt/lt/watch/x,episode-5','https://go3.lt/lt/series/x,vod-4'), true);
 a.equal(leavesPlayer(film,'https://go3.lt/watch/helovinas,vod-1021233?t=5'), false);
 a.equal(leavesPlayer(film,'https://go3.lt/login'), false);
 a.equal(leavesPlayer(film,'https://go3.lt/prisijungti'), false);
 a.equal(leavesPlayer(film,'https://auth.go3.lt/movies/x'), false);
 a.equal(leavesPlayer('https://go3.lt/movies/x,vod-1','https://go3.lt/'), false);
 a.equal(leavesPlayer('not a url',film), false);
});
