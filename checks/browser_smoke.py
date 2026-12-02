from pathlib import Path
import os
from playwright.sync_api import sync_playwright,expect
ROOT=Path(__file__).resolve().parents[1]
with sync_playwright() as p:
    options={}
    if os.environ.get('CHROMIUM_PATH'):options['executable_path']=os.environ['CHROMIUM_PATH']
    browser=p.chromium.launch(**options)
    artifacts=ROOT/'artifacts';artifacts.mkdir(exist_ok=True)
    for w,h,name in [(1440,1000,'desktop'),(390,844,'mobile')]:
        page=browser.new_page(viewport={'width':w,'height':h},color_scheme='light',accept_downloads=True)
        errors=[];page.on('pageerror',lambda e:errors.append(str(e)));page.route('https://fonts.googleapis.com/**',lambda r:r.abort())
        page.set_content((ROOT/'docs/index.html').read_text(),wait_until='domcontentloaded')
        expect(page.locator('#quality')).to_have_text('✓ Controls passed');expect(page.locator('#kpis .card')).to_have_count(4);expect(page.locator('#kpis .card').first).to_contain_text('870')
        for theme in ['light','dark']:
            if theme=='dark':page.locator('#theme').click()
            expect(page.locator('html')).to_have_attribute('data-theme',theme)
            assert page.evaluate('document.documentElement.scrollWidth <= innerWidth+1')
            page.screenshot(path=str(artifacts/f'{name}-{theme}.png'),full_page=True)
        page.locator('nav a[href="#inventory"]').click();page.locator('#sku-filter').select_option('DESK-01');expect(page.locator('#content tbody tr')).to_have_count(1)
        with page.expect_download() as download:page.locator('#export').click()
        text=Path(download.value.path()).read_text();assert 'DESK-01' in text and 'CHAIR-01' not in text
        for route in ['queue','orders','controls','architecture']:
            page.locator(f'nav a[href="#{route}"]').click();expect(page.locator('#content .panel').first).to_be_visible();assert page.evaluate('document.documentElement.scrollWidth <= innerWidth+1')
            if route=='controls':expect(page.locator('.check-row .ok')).to_have_count(6)
        assert not errors,errors;page.close()
    browser.close()
print('Chromium desktop/mobile acceptance passed')
