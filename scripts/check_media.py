"""Probe a public playurl, initialization/index and first fragment without logging signed URLs."""
import subprocess
import sys
import requests
import check_api as api


def fetch(url, start, end):
    headers = {'User-Agent': api.http.headers['User-Agent'], 'Referer': api.http.headers['Referer'],
               'Accept-Encoding': 'identity', 'Range': f'bytes={start}-{end}'}
    with requests.get(url.replace('http:', 'https:'), headers=headers, stream=True, timeout=8) as r:
        if r.status_code != 206 or not r.headers.get('Content-Range','').startswith(f'bytes {start}-{end}/'):
            raise ValueError('range')
        data = r.content
        assert len(data) == end-start+1
        return data


def probe(track, video):
    seg = track['SegmentBase']
    start, end = map(int, seg['indexRange'].split('-'))
    assert seg['Initialization'] == f'0-{start-1}' and end < 1024*1024
    for n, url in enumerate([track['baseUrl']] + (track.get('backupUrl') or [])):
        try:
            header = fetch(url, 0, end)
            index = header[start:]
            assert header[4:8] == b'ftyp' and index[4:8] == b'sidx'
            size = 4 if index[8] == 0 else 8
            offset = int.from_bytes(index[20+size:20+2*size], 'big')
            first = 24 + 2*size
            length = int.from_bytes(index[first:first+4], 'big')
            assert offset == 0 and 0 < length < 16*1024*1024
            data = fetch(url, end+1, end+length)
            assert b'moof' in data and b'mdat' in data
            print(track['codecs'], 'node', n, 'HTTP 206', f'0-{end}', f'{end+1}-{end+length}', 'ftyp/sidx/moof/mdat OK')
            if video and '--frame' in sys.argv:
                r = subprocess.run(['ffmpeg','-v','error','-i','pipe:0','-frames:v','1','-f','framemd5','-'],
                                   input=header+data, capture_output=True, timeout=15)
                assert r.returncode == 0 and any(x.startswith(b'0,') for x in r.stdout.splitlines())
                print('Decoded first video frame')
            return
        except (requests.RequestException, ValueError, AssertionError) as exc:
            print('node', n, type(exc).__name__)
    raise RuntimeError('No usable track')


if __name__ == '__main__':
    finger = api.api('frontend/finger/spi')
    for k in ('3','4'):
        api.http.cookies.set('buvid'+k, finger['b_'+k], domain='.bilibili.com')
    img = api.api('web-interface/nav')['wbi_img']
    seed = ''.join(img[k].split('/')[-1].split('.')[0] for k in ['img_url','sub_url'])
    api.mix = ''.join(seed[i] for i in api.order)
    item = api.api('web-interface/popular', pn=1, ps=20)['list'][0]
    print(item['bvid'], item['cid'])
    dash = api.api('player/wbi/playurl', True, bvid=item['bvid'], cid=item['cid'], qn=80,
                   fnval=4048, fnver=0, fourk=1, voice_balance=0, web_location=1315873, try_look=1)['dash']
    probe(max((t for t in dash['video'] if t['codecs'].startswith('avc') and t['id'] <= 80), key=lambda t:t['id']), True)
    probe(max(dash['audio'], key=lambda t:(t['codecs'].startswith('mp4a'), t['bandwidth'])), False)
