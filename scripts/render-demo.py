"""Embed the Java-generated synthetic snapshot. No local API data is read."""
from pathlib import Path
import json
root = Path(__file__).resolve().parents[1]
raw = (root/'docs/snapshot.json').read_text()
data = json.loads(raw)
assert data['mode'] == 'synthetic Java reference run'
assert set(data) == {'mode','submissions','replays','threads','status','inventory','controls','breakdown','queue','orders','events'}
assert data['orders'] == data['events'] == data['queue'] == []
assert data['submissions'] == 1161 and data['replays'] == 291
assert all(r['consumed'] == r['fulfilled'] for r in data['controls'])
html = (root/'web/index.html').read_text().replace('/*__DATA__*/',raw.strip().replace('<','\\u003c'))
(root/'docs/index.html').write_text(html)
