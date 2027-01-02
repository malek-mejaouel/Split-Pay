# 🚀 SplitPay — Guide de démarrage (pour l'équipe)

Ce document explique **comment récupérer le projet depuis GitHub et le lancer en local**, pas à pas.
L'architecture, le sujet et la répartition du travail sont dans le [README principal](README.md) et le
[Dossier technique](Documentation/Dossier_Technique.md).

---

## 1. Prérequis à installer une seule fois

| Outil | Version | Vérifier |
|---|---|---|
| **Git** | — | `git --version` |
| **Docker Desktop** | — | `docker --version` |
| **JDK (Java)** | **17** | `java -version` |
| **Node.js** | 20+ | `node -v` |
| **Python** | 3.13 | `python --version` |

> ⚠️ Les `pom.xml` ciblent **Java 17**. Un JDK plus récent peut compiler, mais 17 est la valeur de référence.
> Maven n'est pas nécessaire : chaque service fournit son wrapper `mvnw.cmd`.

---

## 2. Récupérer le code (dépôt `master`)

```bash
git clone https://github.com/malek-mejaouel/Split-Pay.git
cd Split-Pay
```

Si vous avez **déjà** cloné le dépôt, récupérez la dernière version :

```bash
git checkout master
git pull origin master
```

---

## 3. Télécharger et démarrer les conteneurs Docker

Toute l'infrastructure (bases PostgreSQL, MySQL, MongoDB, Redis, RabbitMQ, Keycloak, Mailhog) est décrite dans
`docker-compose.infra.yml`. La **première** commande télécharge les images automatiquement :

```bash
# À la racine du projet
docker compose -f docker-compose.infra.yml up -d
```

Vérifier que tout tourne :

```bash
docker compose -f docker-compose.infra.yml ps
```

| Service | Port(s) | Rôle |
|---|---|---|
| account-db | 5441 | PostgreSQL account-service |
| savings-db | 5446 | PostgreSQL savings-service |
| notification-db | 5448 | PostgreSQL notification-service |
| recurring-db | 3308 | MySQL recurring-service (3306 = XAMPP, 3307 = settlement-service) |
| settlement-db / fraud-db | 5444 / 5447 | Bases des autres MS |
| wallet-db | 5442 | Inutilisée : le portefeuille est dans budget-db |
| expense-db | 3309 | MySQL expense-service |
| budget-db | 5449 | PostgreSQL budget-service (budgets et portefeuille) |
| redis | 6379 | fraud-service |
| rabbitmq | 5672 / 15672 | Bus d'événements `splitpay.events` |
| keycloak | 8180 | Authentification (OIDC/JWT) |
| mailhog | 1025 / 8025 | Capture des e-mails |

Tous les conteneurs utilisent l'utilisateur `splitpay` / mot de passe `splitpay_dev_password`.

---

## 4. Configurer Keycloak (une seule fois)

Ouvrez **http://localhost:8180** (admin / admin) et préparez le realm :

1. **Créer le realm** `splitpay` (menu en haut à gauche → *Create realm*).
2. **Rôles** : dans *Realm roles*, créer `STUDENT` et `ADMIN`.
3. **Client** : *Clients* → *Create client*
   - Client ID : `splitpay-web`
   - *Client authentication* : **ON** (client confidentiel)
   - *Valid redirect URIs* : `http://localhost:4200/*`
   - Onglet *Credentials* : copier le **Client secret**.
4. Reporter ce secret si besoin (voir §6) ou le laisser par défaut dans
   `Backend/account-service/user/src/main/resources/application-keycloak.yml`
   (profil local `keycloak`).
5. **Utilisateurs** : créer au moins un compte admin (ex. `admin@splitpay.tn`) avec le rôle `ADMIN`,
   et un compte étudiant avec le rôle `STUDENT`. Cochez *Email verified*.

> Les profils applicatifs (nom, KYC, groupes) sont initialisés par
> `Backend/account-service/user/sql/schema.sql`. Le profil admin porte l'UUID
> `44444444-4444-4444-4444-444444444444`.

---

## 5. Démarrer les services backend (dans l'ordre)

Ouvrez un terminal **par service**. Le `config-server` n'est pas encore développé : il est optionnel.

```powershell
# 1) Annuaire de services
cd Backend/eureka-server
.\mvnw.cmd spring-boot:run

# 2) account-service (profil local : base 5441 + auth Keycloak réelle)
cd Backend/account-service/user
$env:SPRING_PROFILES_ACTIVE="dev,keycloak"
.\mvnw.cmd spring-boot:run

# 3) savings-service (attention : dossier avec un espace)
cd "Backend/savings-service/saving service"
$env:SPRING_PROFILES_ACTIVE="dev,keycloak"
.\mvnw.cmd spring-boot:run

# 4) recurring-service (base MySQL sur 3308)
cd Backend/recurring-service/recurring
$env:SPRING_PROFILES_ACTIVE="dev,keycloak"
.\mvnw.cmd spring-boot:run

# 5) budget-service : budgets et portefeuille (base PostgreSQL sur 5449)
cd Backend/budget-service
$env:SPRING_PROFILES_ACTIVE="dev,keycloak"
.\mvnw.cmd spring-boot:run

# 6) expense-service (base MySQL sur 3309) : alimente les budgets
cd Backend/expense-service
..\budget-service\mvnw.cmd spring-boot:run   # pas de wrapper Maven dans ce dossier

# 7) API Gateway (en dernier : il lit le registre Eureka)
cd Backend/api-gateway
.\mvnw.cmd spring-boot:run
```

> **Pourquoi `dev,keycloak` ?** Le profil `dev` fournit la base PostgreSQL locale (port 5441) et le
> mot de passe de dev ; le profil `keycloak` active la validation JWT et l'enregistrement Eureka.
> Sans profil, l'application utilise la configuration « production » (port 5432, secret via variables
> d'environnement) et échoue au démarrage.

Vérifiez le registre : **http://localhost:8761** doit lister `USER-SERVICE`, `SAVINGS-SERVICE`, `RECURRING-SERVICE`,
`BUDGET-SERVICE`, `EXPENSE-SERVICE`,
`API-GATEWAY`.

---

## 6. Démarrer notification-service (Python)

```powershell
cd Backend/notification-service
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
uvicorn app.main:app --port 8088
```

Il s'enregistre dans Eureka (`NOTIFICATION-SERVICE`) et s'abonne à RabbitMQ
(`user.registered`, `group.created`, `goal.created`, `goal.reached`, `budget.threshold-reached`,
`wallet.credited`, `wallet.debited`, `wallet.payment-failed`, `recurring.occurrence.ready`).

---

## 7. Démarrer le frontend

```powershell
cd Frontend
npm install
npm start
```

L'application est disponible sur **http://localhost:4200**.

---

## 8. URLs utiles

| Interface | URL |
|---|---|
| Application (Angular) | http://localhost:4200 |
| Eureka | http://localhost:8761 |
| RabbitMQ (guest / guest) | http://localhost:15672 |
| Keycloak (admin / admin) | http://localhost:8180 |
| Mailhog | http://localhost:8025 |
| Swagger d'un service | http://localhost:<port>/swagger-ui.html |

---

## 9. Dépannage

| Symptôme | Cause probable | Solution |
|---|---|---|
| `Cannot reach the SplitPay gateway` | Un service est arrêté, ou en-têtes CORS en double | Vérifier que la gateway (8080) tourne ; ne pas ajouter de CORS dans les services |
| Le front affiche des données fictives | `useMockData: true` dans `Frontend/src/environments/environment.ts` | Basculer le flag du module concerné (ex. `liveNotifications`) à `true` |
| Erreur `password authentication failed` au démarrage | Profil non activé | Lancer avec `SPRING_PROFILES_ACTIVE=dev,keycloak` |
| Port 8080 déjà utilisé | Oracle TNS Listener / autre service | Arrêter le service, ou démarrer avec `SERVER_PORT=8090` |
| `Keycloak is not configured` | Client `splitpay-web` ou secret manquant | Re-vérifier le §4 et le secret dans `application-keycloak.yml` |

---

## 10. Arrêter / nettoyer

```bash
# Arrêter l'infrastructure (les données sont conservées)
docker compose -f docker-compose.infra.yml down

# Tout réinitialiser, y compris les bases (⚠️ supprime les données)
docker compose -f docker-compose.infra.yml down -v
```
