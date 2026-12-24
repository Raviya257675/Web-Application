"""End-to-end check of a DISPOSABLE server. It creates accounts, visits and payments,
so never point it at the real hospital database. Standard library only.

Needs: scripts/mail_stub.py running, and a server started with BREVO_ENDPOINT pointing to it,
an administrator, sample data (APP_SEED_ENABLED=true), APP_AUTH_RATE_LIMIT=1000 and
APP_MAIL_COOLDOWN_SECONDS=0. The CI workflow shows the full set of settings.
"""
import json
import os
import re
import time
import urllib.error
import urllib.request
import uuid
from datetime import date, datetime, timedelta, timezone

BASE = os.environ.get('CHECK_URL', 'http://localhost:18084')
MAIL = os.environ.get('CHECK_MAIL', 'http://127.0.0.1:18090/messages')
PASSWORD = 'ReviewPass456!'
RUN = uuid.uuid4().hex[:8]
checks = []
slowest = []


def raw(method, path, token=None, body=None):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    req = urllib.request.Request(BASE + path, method=method, headers=headers,
                                 data=json.dumps(body).encode() if body is not None else None)
    try:
        response = urllib.request.urlopen(req, timeout=60)
    except urllib.error.HTTPError as error:
        response = error
    return response.status, response.read(), response.headers


def call(method, path, token=None, body=None, expected=200):
    started = time.time()
    status, data, _ = raw(method, '/api' + path, token, body)
    slowest.append((round(time.time() - started, 2), f'{method} {path}'))
    assert status == expected, f'{method} {path}: expected {expected}, got {status}: {data[:300]!r}'
    checks.append(f'{method} {path}: {expected}')
    return json.loads(data).get('data') if data else None


def emails(address):
    return [m for m in json.load(urllib.request.urlopen(MAIL)) if m['to'][0]['email'] == address]


def code_for(address, count=1):
    for _ in range(50):
        found = emails(address)
        if len(found) >= count:
            return re.search(r'Code: (\d{6})', found[-1]['textContent']).group(1)
        time.sleep(0.2)
    raise AssertionError('No email arrived for ' + address)


def session(email, password=PASSWORD, expected=200):
    return call('POST', '/auth/login', body={'email': email, 'password': password}, expected=expected)


def login(email, password=PASSWORD, expected=200):
    result = session(email, password, expected)
    return result and result['accessToken']


def register(role, **extra):
    email = f'{role.lower()}-{RUN}@example.com'
    details = {'name': 'Review ' + role.title(), 'email': email, 'password': PASSWORD, 'role': role, **extra}
    email = details['email']
    pending = call('POST', '/auth/register', body=details)
    login(email, expected=401)  # nobody can sign in before proving the address
    code = code_for(email)
    wrong = '000000' if code != '000000' else '111111'
    call('POST', '/auth/register/verify', body={'registrationId': pending['registrationId'], 'code': wrong}, expected=400)
    user = call('POST', '/auth/register/verify', body={'registrationId': pending['registrationId'], 'code': code})
    return email, user


# Hosted safety
for path in ('/', '/login', '/verify-email', '/forgot-password', '/support'):
    status, page, headers = raw('GET', path)
    assert status == 200 and b'<div id="root">' in page, path
    assert headers['Content-Security-Policy'], 'Missing Content-Security-Policy'
for path in ('/h2-console', '/h2-console/', '/swagger-ui.html', '/v3/api-docs'):
    status, page, _ = raw('GET', path)
    assert status in (401, 403, 404), f'{path} is open: {status}'
call('GET', '/users', expected=401)
call('POST', '/auth/register', body={'name': 'Second admin', 'email': f'admin-{RUN}@example.com',
                                     'password': PASSWORD, 'role': 'ADMIN'}, expected=403)

# Accounts and approval
admin = login(os.environ.get('CHECK_ADMIN_EMAIL', 'ci-admin@example.com'),
              os.environ.get('CHECK_ADMIN_PASSWORD', 'CiOnlyPassword456!'))
department = call('POST', '/departments', admin, {'name': 'Review ' + RUN, 'consultationFee': 1500})
patient_email, patient_user = register('PATIENT')
patient = login(patient_email)
call('POST', '/departments', patient, {'name': 'Not allowed', 'consultationFee': 1}, expected=403)
staff = {}
for role, extra in (('DOCTOR', {'professionalLicense': 'REVIEW-1', 'departmentId': department['id'], 'specialization': 'General practice'}),
                    ('RECEPTIONIST', {}), ('PHARMACIST', {'professionalLicense': 'REVIEW-2'})):
    email, user = register(role, **extra)
    login(email, expected=403)  # verified, but waiting for the administrator
    call('PATCH', f"/users/{user['id']}/review", admin, {'approve': True, 'note': 'Review'})
    staff[role] = login(email)
doctor, pharmacist = staff['DOCTOR'], staff['PHARMACIST']
doctor_id = call('GET', '/doctors/me', doctor)['id']
patient_id = call('GET', '/auth/me', patient)['patientId']

# Visit: availability, booking, record, invoice, payment, PDF
call('PATCH', f'/doctors/{doctor_id}/availability', doctor, {'slots': [
    {'dayOfWeek': day, 'startTime': '09:00', 'endTime': '12:00', 'slotMinutes': 30} for day in range(1, 8)]})
booking = {'doctorId': doctor_id, 'dateTime': f'{date.today() + timedelta(days=2)}T10:00:00', 'durationMinutes': 30, 'reason': 'Review'}
visit = call('POST', '/appointments', patient, booking)
call('POST', '/appointments', patient, booking, expected=409)
medicine = call('POST', '/pharmacy/medicines', pharmacist, {'name': 'Review tablet ' + RUN, 'sku': RUN, 'price': 10, 'unit': 'tablet'})
call('POST', f"/pharmacy/medicines/{medicine['id']}/stock", pharmacist,
     {'batchNo': RUN, 'quantity': 20, 'expiryDate': str(date.today() + timedelta(days=200))})
test = call('GET', '/lab/tests', doctor)[0]
call('PATCH', f"/appointments/{visit['id']}/complete", doctor, {})
call('POST', '/medical-records', doctor, {'appointmentId': visit['id'], 'diagnosis': 'Synthetic review',
     'prescription': [{'medicineName': medicine['name'], 'dosage': '1', 'quantity': 6}], 'labTestIds': [test['id']]})
invoice = call('GET', '/billing', patient)[0]
call('POST', f"/billing/invoice/{invoice['id']}/pay", patient, {'amount': 100, 'method': 'CARD'})
status, pdf, _ = raw('GET', f"/api/billing/invoice/{invoice['id']}/pdf", patient)
assert status == 200 and pdf.startswith(b'%PDF-'), 'Invoice must be a PDF'

# A second patient has a separate account and cannot see the first patient's data
other_email, _ = register('PATIENT', name='Other Patient', email=f'other-{RUN}@example.com')
other = login(other_email)
call('GET', f"/billing/invoice/{invoice['id']}/pdf", other, expected=403)
call('GET', f"/appointments/{visit['id']}", other, expected=403)
assert call('GET', '/billing', other) == [] and call('GET', '/medical-records', other) == []

# Pharmacy and laboratory
prescription = call('GET', '/medical-records/prescriptions', patient)[0]
call('POST', '/pharmacy/dispense', pharmacist, {'prescriptionId': prescription['id']})
assert call('GET', f"/pharmacy/medicines/{medicine['id']}", pharmacist)['stockQuantity'] == 14
order = call('GET', '/lab/orders', patient)[0]
call('PATCH', f"/lab/orders/{order['id']}/collect", admin, {'technician': 'Review'})
call('PATCH', f"/lab/orders/{order['id']}/result", admin, {'resultValue': '5.0'})
assert call('GET', '/lab/orders', patient)[0]['status'] == 'COMPLETED'

# Wards
bed = call('GET', '/wards/beds/available', admin)[0]
admission = call('POST', '/wards/admissions', admin, {'patientId': patient_id, 'doctorId': doctor_id, 'bedId': bed['id'], 'diagnosis': 'Review'})
call('POST', f"/wards/admissions/{admission['id']}/discharge", admin, {'notes': 'Review'})
assert any(b['id'] == bed['id'] for b in call('GET', '/wards/beds/available', admin)), 'Bed was not released'

# Feedback, notifications, assistant status, dashboards
item = call('POST', '/feedback', patient, {'category': 'GENERAL', 'subject': 'Review', 'message': 'Synthetic review message'}, expected=201)
call('GET', '/feedback', patient, expected=403)
call('PATCH', f"/feedback/{item['id']}", admin, {'status': 'RESOLVED'})
assert call('GET', '/feedback/mine', patient)[0]['status'] == 'RESOLVED'
assert call('GET', '/notifications', patient), 'Patient should have notifications'
call('GET', '/public/assistant/status')
for token in (admin, doctor, patient, pharmacist, staff['RECEPTIONIST']):
    call('GET', '/dashboard', token)

# Hospital time is Sri Lankan, wherever the server runs
colombo = datetime.now(timezone(timedelta(hours=5, minutes=30))).replace(tzinfo=None)
assert abs(datetime.fromisoformat(item['createdAt'][:19]) - colombo) < timedelta(minutes=5), item['createdAt']

# Session refresh, then a password reset ends old sessions
refreshed = call('POST', '/auth/refresh', body={'refreshToken': session(patient_email)['refreshToken']})
call('GET', '/auth/me', refreshed['accessToken'])
sent = len(emails(patient_email))
call('POST', '/auth/password/forgot', body={'email': patient_email})
call('POST', '/auth/password/forgot', body={'email': f'nobody-{RUN}@example.com'})
code = code_for(patient_email, sent + 1)
call('POST', '/auth/password/reset', body={'email': patient_email, 'code': code, 'newPassword': 'ChangedPass789!'})
login(patient_email, expected=401)
call('GET', '/auth/me', patient, expected=401)
login(patient_email, 'ChangedPass789!')
print(json.dumps({'passed': len(checks), 'patientEmail': patient_email, 'slowestSeconds': sorted(slowest, reverse=True)[:6]}, indent=2))
