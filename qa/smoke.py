"""Exercise the running MariaDB-backed app; remove only records this script creates."""
import json
import os
import urllib.request
import urllib.error
import http.cookiejar
from datetime import date, timedelta

BASE = os.environ.get('PLANNER_URL', 'http://localhost:9088')
created = []
client=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
security_token=None

def request(method, path, body=None, expected=200):
    data = json.dumps(body).encode() if body is not None else None
    headers={'Content-Type': 'application/json'}
    if method not in ('GET','HEAD','OPTIONS'):
        token=request('GET','/api/auth/csrf')
        headers[token['headerName']]=token['token']
    req = urllib.request.Request(BASE + path, data=data, method=method, headers=headers)
    try:
        with client.open(req, timeout=15) as response:
            assert response.status == expected, (path, response.status)
            raw = response.read()
            return json.loads(raw) if raw else None
    except urllib.error.HTTPError as error:
        assert error.code == expected, (path, error.code, error.read().decode())

def main():
    now = date.today()
    assert request('GET', '/actuator/health')['status'] == 'UP'
    email=os.environ.get('PLANNER_EMAIL');password=os.environ.get('PLANNER_PASSWORD')
    if not email or not password: raise SystemExit('Set PLANNER_EMAIL and PLANNER_PASSWORD to an existing test account before running this script.')
    request('POST','/api/auth/login',{'email':email,'password':password})
    with urllib.request.urlopen(BASE, timeout=10) as page:
        assert 'ClearNest' in page.read().decode()
    for mode in ('MONTHLY', 'DAILY'):
        loan = request('POST', '/api/loans', {
            'name': 'QA temporary loan', 'lender': 'QA lender', 'category': 'HOME',
            'principal': 1000000, 'annualRate': 8.5, 'termMonths': 240, 'emi': 9000,
            'openingDate': str(now - timedelta(days=30)), 'firstPaymentDate': str(now),
            'interestMethod': mode, 'reminderDays': 3
        }, 201)
        loan_id = loan['loan']['id']
        created.append(loan_id)
        assert loan['loan']['emi'] == 9000
        path = f'/api/loans/{loan_id}'
        comparison = request('POST', path + '/scenarios', {'oneTime': 100000, 'monthlyExtra': 5000})
        assert comparison['interestSaved'] > 0 and comparison['monthsSaved'] > 0
        assert comparison['scenario']['schedule'][-1]['balance'] == 0
        target = str(now.replace(year=now.year+5))
        goal = request('POST', path + '/target-plan', {'targetDate': target})
        assert goal['monthlyPlan']['payoffDate'] <= target
        assert goal['oneTimePlan']['payoffDate'] <= target
        request('PUT', path + '/goal', {'targetDate': target})
        details = {key: loan['loan'][key] for key in ('name','lender','category','principal','annualRate','termMonths','emi','openingDate','firstPaymentDate','interestMethod','reminderDays')}
        details['name'] = 'QA edited temporary loan'
        updated = request('PUT', path, details)
        assert updated['loan']['name'] == details['name']
        extra = request('POST', path + '/payments', {'type': 'EXTRA', 'amount': 100000, 'paidOn': str(now), 'note': 'QA extra'}, 201)
        view = next(v for v in request('GET', '/api/loans') if v['loan']['id'] == loan_id)
        assert view['balance'] == 900000
        emi = request('POST', path + '/payments', {'type': 'EMI', 'amount': 0.01, 'paidOn': str(now), 'note': 'QA EMI'}, 201)
        assert emi['amount'] == 9000 and emi['interestPart'] > 0
        request('DELETE', path + f'/payments/{extra["id"]}', expected=400)
        request('DELETE', path + f'/payments/{emi["id"]}', expected=204)
        request('DELETE', path + f'/payments/{extra["id"]}', expected=204)
        view = next(v for v in request('GET', '/api/loans') if v['loan']['id'] == loan_id)
        assert view['balance'] == 1000000
        request('POST', path + '/payments', {'type': 'EXTRA', 'amount': 1, 'paidOn': str(now + timedelta(days=1)), 'note': ''}, 400)
    request('POST','/api/auth/logout',expected=204)
    request('GET','/api/loans',expected=401)
    # Sign back in so the finally block can remove only this run's temporary loans.
    request('POST','/api/auth/login',{'email':email,'password':password})
    print('PASS: MariaDB health, authenticated sessions, both interest modes, bank EMI, prepayment comparison, loan edit, target plan, saved goal, payments, undo, validation, and logout.')

try:
    main()
finally:
    for loan_id in created:
        request('DELETE', f'/api/loans/{loan_id}', expected=204)
