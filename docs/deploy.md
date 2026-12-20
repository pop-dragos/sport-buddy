# Deploy public: Neon + Render + Vercel (gratuit)

```
Browser -> Vercel (frontend + rewrite /api) -> Render (Docker, Spring Boot) -> Neon (PostgreSQL)
```

Ordinea contează: Render are nevoie de baza de date, Vercel are nevoie de adresa Render, iar Render are apoi nevoie de adresa Vercel.

## 0. Înainte de orice

- Repo-ul trebuie să fie pe GitHub și accesibil contului tău (Render și Vercel citesc din el). Dacă repo-ul e al altcuiva, ai nevoie de drepturi de admin sau de un fork.
- Codul din acest document trebuie să fie în `main` (după ce ai făcut merge la PR).
- Pregătește un secret JWT propriu, de cel puțin 32 de caractere. Într-un terminal PowerShell:
  ```powershell
  -join ((48..57)+(65..90)+(97..122) | Get-Random -Count 48 | ForEach-Object {[char]$_})
  ```
  Păstrează-l într-un loc sigur (nu în Git).

## 1. Neon (baza de date)

1. Cont pe neon.com, apoi **Create project**. Alege regiunea cea mai apropiată de Render (de exemplu Frankfurt).
2. Pe pagina proiectului: **Connect**. Alege baza `neondb` (sau cea creată) și copiază **host-ul**, **utilizatorul** și **parola**.
3. URL-ul JDBC are forma (cu `sslmode=require`, obligatoriu):
   ```
   jdbc:postgresql://<host>/<baza>?sslmode=require
   ```
   Utilizatorul și parola se dau separat (nu în URL).
4. Neon adoarme calculul după 5 minute fără activitate și îl pornește la prima conexiune. Planul gratuit are o cotă lunară de ore de calcul.

## 2. Brevo (emailuri)

Render gratuit blochează porturile SMTP (25, 465, 587), deci Gmail prin SMTP nu merge. Brevo trimite prin API HTTPS.

1. Cont pe brevo.com (plan gratuit, 300 de emailuri pe zi).
2. **Senders, Domains & Dedicated IPs** -> **Senders** -> adaugă adresa de la care trimiți și confirmă-o din emailul primit. Brevo poate cere și un domeniu verificat; dacă refuză o adresă `@gmail.com`, ai nevoie de un domeniu propriu.
3. **SMTP & API** -> **API Keys** -> **Generate a new API key**. Copiaz-o (începe cu `xkeysib-`).
4. Emailurile pot ajunge în Spam. Pentru demonstrație, spune-le colegilor să verifice acolo.

## 3. Render (backend)

1. Cont pe render.com, **New** -> **Web Service** -> conectează repo-ul GitHub.
2. Setări:
   - **Language**: Docker
   - **Root Directory**: `backend`
   - **Branch**: `main`
   - **Instance Type**: Free
   - **Health Check Path**: `/api/health`
3. **Environment Variables** (Add):

   | Variabilă | Valoare |
   |---|---|
   | `SPRING_DATASOURCE_URL` | URL-ul JDBC de la Neon (pasul 1) |
   | `SPRING_DATASOURCE_USERNAME` | utilizatorul Neon |
   | `SPRING_DATASOURCE_PASSWORD` | parola Neon |
   | `APP_JWT_SECRET` | secretul de 32+ caractere |
   | `APP_FRONTEND_URL` | lasă gol acum; îl completezi la pasul 5 |
   | `APP_MAIL_BREVO_API_KEY` | cheia Brevo |
   | `APP_MAIL_FROM` | `SportBuddy <adresa.verificata@exemplu.ro>` |
   | `APP_SEED_DEMO` | `true` pentru conturi demo (parola `demo123`, publică), altfel lasă gol |
   | `APP_GOOGLE_CLIENT_ID` | îl completezi la pasul 6 |

   `SPRING_PROFILES_ACTIVE=prod` e deja în imagine. Dacă pornirea eșuează cu un mesaj despre `APP_JWT_SECRET` sau profil, citește-l: e protecția din `StartupGuard`.
4. **Create Web Service**. Prima construire durează câteva minute. La final primești o adresă de forma `https://<nume>.onrender.com`. Verifică `https://<nume>.onrender.com/api/health` (răspuns: `{"status":"ok"}`).
5. Prima pornire creează tabelele și încarcă catalogul (sporturi, orașe, terenuri).

## 4. Vercel (frontend)

1. În `frontend/vercel.json`, înlocuiește `https://sportbuddy-api.onrender.com` cu adresa Render de la pasul 3. Fă commit și push.
2. Cont pe vercel.com, **Add New** -> **Project** -> importă repo-ul.
3. **Root Directory**: `frontend`. Framework: Vite (detectat). Nu adăuga variabile.
4. **Deploy**. Primești `https://<proiect>.vercel.app`.
5. Fișierul `vercel.json` trimite `/api/*` către Render (deci nu există CORS) și orice altă cale către `index.html` (React Router).

## 5. Leagă backend-ul de frontend

În Render -> serviciul -> **Environment**: `APP_FRONTEND_URL` = adresa Vercel, fără `/` la final. Salvează (serviciul repornește). Linkurile din emailuri (confirmare cont, resetare parolă) duc acum la site-ul public.

## 6. Google Sign-In

1. console.cloud.google.com -> proiectul tău -> **APIs & Services** -> **Credentials** -> Client ID-ul de tip Web.
2. La **Authorized JavaScript origins** adaugă adresa Vercel (`https://<proiect>.vercel.app`). Salvează.
3. Pune Client ID-ul în Render, la `APP_GOOGLE_CLIENT_ID`.
4. **OAuth consent screen** -> **Publish app**. Până atunci (modul Testing) se pot conecta doar adresele din Test users.
5. Paginile `/termeni` și `/confidentialitate` există deja. Dacă Google nu acceptă `*.vercel.app` ca domeniu autorizat, rămâi în Testing sau folosește un domeniu propriu.

## 7. Verificare

- `https://<proiect>.vercel.app` se deschide, pagina de login apare.
- Creezi un cont, primești emailul de confirmare.
- Încarci o poză de profil, apoi reîncarci pagina: poza rămâne (e în baza de date).
- Cu `APP_SEED_DEMO=true`: te conectezi cu `andrei` / `demo123`.

## Limite ale planului gratuit

- **Render adoarme după 15 minute fără cereri.** Prima cerere durează până la un minut; aplicația afișează un mesaj în acest timp. Cât timp e adormit, jobul care confirmă automat lobby-urile nu rulează; la trezire își continuă munca.
- **Nu pune un ping non-stop** (de exemplu UptimeRobot) ca să-l ții treaz: jobul de confirmare interoghează baza la fiecare minut, deci Neon n-ar mai adormi și ți-ar consuma cota lunară. Pornește un ping doar înainte de o demonstrație și oprește-l după.
- Pe Render gratuit, heap-ul e limitat de cei 512 MB de RAM. `JAVA_OPTS` din `backend/Dockerfile` e reglat pentru asta.
- Pozele de profil sunt în baza de date (tabelul `user_avatars`), maximum 2 MB fiecare. Neon gratuit are un spațiu limitat.

## Local

`docker compose up --build` (vezi README) pornește cu profilul `dev`: conturi demo, antetul `X-Dev-User` și portul API legat doar de `127.0.0.1`. Imaginea backend, rulată fără `SPRING_PROFILES_ACTIVE`, pornește în `prod`.
