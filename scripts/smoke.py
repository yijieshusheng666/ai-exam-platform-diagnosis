"""Run only against a disposable, seeded local database. Creates exams and grades."""
import json
import os
import time
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta
from urllib.error import HTTPError
from urllib.request import Request, urlopen

BASE = 'http://127.0.0.1:' + str(int(os.getenv('SERVER_PORT', '8080'))) + '/api'


def call(path, token=None, body=None, method=None, code=0):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    payload = None if body is None else json.dumps(body).encode()
    try:
        response = urlopen(Request(BASE + path, payload, headers, method=method), timeout=30)
    except HTTPError as err:
        response = err
    with response:
        result = json.load(response)
    assert result['code'] == code, (path, result.get('code'), result.get('message'))
    return result.get('data')


def login(name):
    return call('/auth/login', body=dict(username=name, password='123456'))['token']


def main():
    if not __debug__ or os.getenv('EXAM_SMOKE') != '1' or not call('/auth/config')['demo']:
        raise SystemExit('Use an isolated demo database and set EXAM_SMOKE=1')
    t, other, a, b = map(login, ['teacher1', 'teacher2', 'stu11', 'stu12'])
    users = call('/users', other)['records']
    assert users and all(u['classId'] == 2 and 'sessionToken' not in u for u in users)
    template = dict(totalScore=20, typeConfigs=[
        dict(type='SINGLE', count=2, score=3), dict(type='MULTI', count=1, score=4),
        dict(type='SHORT', count=1, score=10)], difficultyDist={'3': 1}, excludeRecentExams=False)
    body = dict(subjectId=1, title='回归测试卷', constraints=template)
    paper = call('/papers/generate', t, body)['paper']
    assert paper['integrity']['passed'] and paper['totalScore'] == 20
    now = datetime.now().replace(microsecond=0)
    plan = dict(title='回归测验', classIds=[1], duration=10, paperId=paper['id'],
                startAt=(now - timedelta(minutes=2)).isoformat(), endAt=(now + timedelta(hours=2)).isoformat())
    call('/exams', other, plan, code=403)
    future = call('/exams', t, dict(plan, startAt=(now + timedelta(minutes=5)).isoformat()))
    assert not call(f"/exams/{future['id']}/paper", a)['contentAvailable']
    locked = call('/exams', t, dict(plan, duration=1, title='到时自动交卷', allowEarlySubmit=False))
    sid = call(f"/exams/{locked['id']}/start", b, {})['sessionId']
    call(f'/sessions/{sid}/submit', b, {}, code=409)
    exam = call('/exams', t, plan)
    path = f"/exams/{exam['id']}"
    for suffix in ['', '/score-preview', '/grading-queue']:
        call(path + suffix, other, code=403)
    session = call(path + '/start', a, {})['sessionId']
    sp = f'/sessions/{session}'
    call(sp, b, code=403)
    call(path + '/publish-scores', t, {}, code=409)
    call(sp + '/scores', a, code=409)
    questions = call(path + '/paper', a)['questions']
    answers = []
    for q in questions:
        assert 'answer' not in q and 'analysis' not in q
        value = {'SINGLE': 'A', 'MULTI': ['A', 'B'], 'SHORT': '函数的定义域'}[q['type']]
        item = dict(questionId=q['questionId'], content=value, marked=True)
        answers.append(item)
        call(sp + '/answers', a, item)
    saved = call(sp, a)['answers']
    assert {x['questionId']: x['content'] for x in saved} == {x['questionId']: x['content'] for x in answers}
    with ThreadPoolExecutor(2) as pool:
        submitted = list(pool.map(lambda _: call(sp + '/submit', a, dict(answers=answers)), range(2)))
    assert sum(r['idempotent'] for r in submitted) == 1
    call(sp + '/answers', a, answers[0], code=409)
    call(path + '/publish-scores', t, {}, code=409)
    queue = call(path + '/grading-queue', t)
    assert queue['pendingCount'] == 1, queue['pendingCount']
    stats = '/statistics?examId=' + str(exam['id'])
    assert call(stats, t)['byExam'][0]['pendingCount'] == queue['pendingCount']
    item = next(i for i in queue['items'] if i['type'] == 'SHORT')
    grade = f"/gradings/{item['gradingId']}"
    call(grade, t, dict(finalScore=11), 'PUT', 400)
    call(grade, t, dict(finalScore=6), 'PUT')
    call(path + '/publish-scores', t, {})
    call(grade, t, dict(finalScore=7), 'PUT', 409)
    old = call(path, a)['myScore']
    assert sum(s['score'] for s in call(sp + '/scores', a)) == old
    for _ in range(50):
        if call(path, a)['status'] == 'DIAGNOSED':
            break
        time.sleep(.2)
    diagnosis = call('/diagnosis/student/6?examId=' + str(exam['id']), a)
    assert diagnosis['items'] and diagnosis['classRank'] == 1 and diagnosis['classSize'] == 1
    summary = call(stats, t)['byExam'][0]
    assert summary['pendingCount'] == 0 and summary['scoreCount'] == 1
    review = call(sp + '/score-review', a, dict(questionId=item['questionId'], reason='请复核步骤分'))
    review_path = f"/score-reviews/{review['id']}"
    call(review_path, t, dict(approved=True, newScore=12), 'PUT', 400)
    call(review_path, t, dict(approved=True, newScore=9), 'PUT')
    assert call(path, a)['myScore'] == old + 3
    assert call('/statistics?examId=' + str(exam['id']), other)['examCount'] == 0
    wrong = call('/wrong-items', a)
    assert wrong['studentId'] == 6 and wrong['items']
    detail = call('/wrong-items/' + str(wrong['items'][0]['id']), a)
    assert 'myAnswer' in detail and 'standardAnswer' in detail
    call('/auth/logout', a, {})
    call('/auth/me', a, code=401)
    print('PASS', path, 'session', session, 'timer session', sid)


if __name__ == '__main__':
    main()
