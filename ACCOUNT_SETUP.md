# Running the application with your own accounts

Needs Java 21 or newer. Run every command from the project folder, so that the same database opens each time.

## 1. Create the administrator (once)

Stop any running backend with Ctrl+C, then:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\SETUP-ADMIN.ps1
```

Enter your email address and a password of at least 12 characters. The application then starts, and the administrator is saved. Nothing changes if an administrator already exists. This is the only way to create one.

## 2. Normal start

```powershell
java -jar .\hospital-management-system.jar
```

Wait for `Started HmsApplication`, then open http://localhost:8080.

To fill an empty hospital with invented Sri Lankan sample data, stop the application and run this once. It backs up your database first:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\LOAD-SAMPLE-DATA.ps1
```

## 3. Create other accounts

1. Choose **Create an account** and fill in the form.
2. Enter the 6-digit code. On this computer no email is sent: **the code is printed in the backend terminal**. The hosted site sends a real email.
3. Patients can now sign in. Doctors, receptionists and pharmacists must wait until the administrator approves them in **Staff approvals**.

Create a department before a doctor registers. The doctor must publish availability before patients can book.

**Forgot password?** on the sign-in page sends a code in the same way. A new password signs out every other device.

## Send real email from this computer (optional)

```powershell
$env:APP_MAIL_PROVIDER = 'brevo'
$env:APP_MAIL_FROM = Read-Host 'Sender address verified in Brevo'
$k = Read-Host 'Brevo API key' -AsSecureString
$env:BREVO_API_KEY = [Net.NetworkCredential]::new('', $k).Password
java -jar .\hospital-management-system.jar
```

## Your data

Accounts are stored in `data/meridian.mv.db`, and passwords only as BCrypt hashes. **Never delete the `data` folder.** To back it up, stop the application and copy the folder.

## Rebuild after changing code

Stop the application, then run `build-from-source.bat`. It needs JDK 21 or newer and Node.js 20 or newer.
