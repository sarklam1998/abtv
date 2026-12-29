"""Anonymous read-only smoke test. Requires requests. Never prints session data or stream URLs."""
import base64
import secrets
import hashlib
import time
from urllib.parse import urlencode, quote
import requests

http = requests.Session()
http.headers.update({
    'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36',
    'Referer': 'https://www.bilibili.com/'
})
order = [46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13]


def api(path, signed=False, **params):
    if path == 'player/wbi/playurl':
        def token(lo, hi):
            return base64.b64encode(secrets.token_bytes(lo + secrets.randbelow(hi-lo+1))).decode()[:-2]
        params.update(gaia_source='pre-load', isGaiaAvoided='true', dm_img_list='[]',
                      dm_img_str=token(16,64), dm_cover_img_str=token(32,128),
                      dm_img_inter='{"ds":[],"wh":[0,0,0],"of":[0,0,0]}')
    if signed:
        params['wts'] = int(time.time())
        query = urlencode(sorted(params.items()), quote_via=quote)
        params = query + '&w_rid=' + hashlib.md5((query + mix).encode()).hexdigest()
    for attempt in range(3):
        try:
            r = http.get('https://api.bilibili.com/x/' + path, params=params, timeout=15)
            obj = r.json()
            print(path, r.status_code, obj['code'])
            if obj['code'] == 0 or (path.endswith('/nav') and obj['code'] == -101):
                return obj['data']
        except (requests.RequestException, ValueError):
            print(path, 'network/format error')
        time.sleep(attempt + 1)
    raise RuntimeError(path)


if __name__ == '__main__':
    finger = api('frontend/finger/spi')
    for key in ('3', '4'):
        http.cookies.set('buvid' + key, finger['b_' + key], domain='.bilibili.com')
    img = api('web-interface/nav')['wbi_img']
    seed = ''.join(img[k].split('/')[-1].split('.')[0] for k in ['img_url', 'sub_url'])
    mix = ''.join(seed[i] for i in order)
    hot = api('web-interface/popular', pn=1, ps=20)['list']
    print('热门', len(hot))
    results = api('web-interface/wbi/search/type', True, search_type='video', keyword='安卓', page=1, pagesize=20, order='totalrank')['result']
    assert results
    print('搜索', len(results))
    bvid = hot[0]['bvid']
    view = api('web-interface/view', bvid=bvid, _=int(time.time()*1000))
    cid = view['pages'][0]['cid']
    print('详情', bvid, len(view['pages']))
    dash = api('player/wbi/playurl', True, bvid=bvid, cid=cid, qn=80, fnval=4048, fnver=0, fourk=1, voice_balance=0, web_location=1315873, try_look=1)['dash']
    assert dash['video'] and dash['audio']
    print('DASH 视频 / 音频', len(dash['video']), len(dash['audio']))
    print('相关', len(api('web-interface/archive/related', bvid=bvid)))
    print('热门排行样本', len(api('web-interface/popular', pn=1, ps=50)['list']))
    print('入站必刷', len(api('web-interface/popular/precious', page_size=50, page=1)['list']))
    for track in [dash['video'][0], dash['audio'][0]]:
        assert track.get('SegmentBase', {}).get('Initialization')
        assert track['SegmentBase']['indexRange']
    import zlib
    r = requests.get(f'https://comment.bilibili.com/{cid}.xml',
                     headers={'User-Agent': http.headers['User-Agent'], 'Referer': http.headers['Referer']},
                     timeout=20)
    xml = r.content
    if b'<' not in xml[:32]:
        xml = zlib.decompress(xml, -15)
    print('弹幕 XML', r.status_code, xml.count(b'<d p='))
    assert b'<i>' in xml
