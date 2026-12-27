"""Exercise the packaged app in local Chrome with a disposable demo database."""
import os
from datetime import datetime, timedelta

from playwright.sync_api import expect, sync_playwright
from smoke import BASE, call, login

ORIGIN = BASE.removesuffix('/api')


def check_navigation(browser, username):
    page = browser.new_page(viewport={'width': 1366, 'height': 835})
    errors = []
    page.on('pageerror', lambda error: errors.append(str(error)))
    page.on('response', lambda res: errors.append(res.url) if res.status >= 400 else None)
    page.goto(ORIGIN + '/login')
    page.locator('#username').fill(username)
    page.locator('#password').fill('123456')
    page.keyboard.press('Enter')
    page.wait_for_url('**/home')
    expect(page.locator('.metric')).to_have_count(4)
    routes = page.locator('nav a').evaluate_all('els => els.map(e => e.href)')
    assert routes
    for url in routes:
        page.goto(url, wait_until='networkidle')
        expect(page.locator('main')).to_be_visible()
        assert page.url == url
        for width in (1366, 390):
            page.set_viewport_size({'width': width, 'height': 844})
            assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), (url, width)
    assert not errors, (username, errors)
    print('PASS', username, len(routes), 'routes')
    page.close()


def check_resume(browser):
    teacher = login('teacher1')
    paper = call('/papers/generate', teacher, dict(
        title='浏览器验证卷', subjectId=1,
        constraints=dict(totalScore=10, typeConfigs=[dict(type='SINGLE', count=2, score=5)],
                         difficultyDist={'3': 1}, excludeRecentExams=False)))['paper']
    now = datetime.now().replace(microsecond=0)
    exam = call('/exams', teacher, dict(
        title='断线续答验证', classIds=[1], duration=10, paperId=paper['id'],
        startAt=(now - timedelta(minutes=1)).isoformat(), endAt=(now + timedelta(hours=1)).isoformat()))
    page = browser.new_page(viewport={'width': 390, 'height': 844})
    page.on('dialog', lambda dialog: dialog.accept())
    page.goto(ORIGIN + '/login')
    page.locator('#username').fill('stu13')
    page.locator('#password').fill('123456')
    page.keyboard.press('Enter')
    page.wait_for_url('**/home')
    page.goto(ORIGIN + '/student/exams')
    page.locator('article').filter(has_text=exam['title']).get_by_text('开始作答').first.click()
    page.wait_for_url(f"**/student/exams/{exam['id']}/take")
    options = page.locator('button.option')
    options.first.focus()
    page.keyboard.press('Space')
    expect(options.first).to_have_attribute('aria-pressed', 'true')
    expect(page.get_by_text('已同步')).to_be_visible()
    page.context.set_offline(True)
    options.nth(1).click()
    expect(page.get_by_text('同步中断')).to_be_visible()
    page.context.set_offline(False)
    expect(page.get_by_text('已同步')).to_be_visible()
    page.reload()
    expect(options.nth(1)).to_have_attribute('aria-pressed', 'true')
    page.get_by_role('button', name='交卷', exact=True).click()
    page.get_by_role('button', name='返回考试列表', exact=True).click()
    page.wait_for_url('**/student/exams')
    page.close()
    print('PASS keyboard, offline, resume, submit')


if __name__ == '__main__':
    if not __debug__ or os.getenv('EXAM_SMOKE') != '1' or not call('/auth/config')['demo']:
        raise SystemExit('Use an isolated demo database and set EXAM_SMOKE=1')
    with sync_playwright() as playwright:
        chrome = playwright.chromium.launch(channel='chrome', headless=True)
        for name in ['teacher1', 'stu11', 'admin', 'jiaowu', 'zuzhang']:
            check_navigation(chrome, name)
        check_resume(chrome)
        chrome.close()
