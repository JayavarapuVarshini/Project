# CraveDash – Cloud Deployment (Docker + Terraform + AWS)

The whole app (7 microservices + PostgreSQL) runs in Docker on one AWS EC2 server. Terraform creates that server, and the public **deployment URL** is `http://<EC2-IP>:8000`.

```
                    Internet
                       │
     http://<EC2-IP>:8000 (gateway)    http://<EC2-IP>:9000 (Eureka)
                       │
┌──────────── AWS EC2 t3.medium (created by Terraform) ────────────┐
│  Docker Compose                                                   │
│   gateway:8000 ─► authservice:8004                                │
│        │       ─► restaurantservice:8001 ◄─┐                      │
│        │       ─► orderservice:8002 ───────┘ ◄─┐   (Eureka)       │
│        │       ─► paymentservice:8005 ─────────┘                  │
│        └──────► trafficservice:8006                               │
│   eurekaserver:9000   postgres:5432 (volume pgdata)               │
└───────────────────────────────────────────────────────────────────┘
```

## Files used for deployment

| File | What it does |
|---|---|
| `*/Dockerfile` (one per service) | Builds the service with Maven, then runs it on a small Java 21 image |
| `docker-compose.yml` | Starts PostgreSQL + all 7 services together, with the right settings |
| `.env.example` | Database password and JWT secret for Docker (copy to `.env`) |
| `terraform/` | Creates the AWS server, the firewall (ports 8000, 9000, 22) and a fixed public IP; installs Docker and starts the app |
| `.github/workflows/ci.yml` | On every push: runs all tests and builds the Docker images |

Eclipse is not affected: every setting falls back to your local values (localhost, port 5432, your password) when no environment variable is set.

---

## Step 1 – Test with Docker on your laptop

1. Install **Docker Desktop** (https://www.docker.com/products/docker-desktop/). On Windows, allow WSL 2 when asked, restart, and open Docker Desktop until it says *Engine running*.
2. **Stop all services running in Eclipse** (red ■ in the Console), because Docker needs ports 8000 and 9000.
3. Open **Command Prompt** in the folder that contains `docker-compose.yml`:
   ```
   cd D:\project-soa-review2\project-soa\project-soa
   copy .env.example .env
   docker compose up -d --build
   ```
   The first build takes **10–20 minutes** (it downloads Maven libraries inside Docker).
4. Check that all 8 containers are running:
   ```
   docker compose ps
   ```
5. Wait 1–2 minutes, then open http://localhost:9000: all 6 services must be **UP**.
6. Run the requests from `CraveDash-Endpoints-Simple.txt`. Docker has its **own new database**, so register, log in and add the restaurant and menu again.
7. Logs if something fails: `docker compose logs gateway` (or `orderservice`, `paymentservice` …).
8. Stop: `docker compose down`.

## Step 2 – Put the project on GitHub

1. Create a **public** repository on https://github.com (e.g. `cravedash`). Public, so the AWS server can download it without a password.
2. Install Git (https://git-scm.com) if needed. In the **same folder** as `docker-compose.yml`:
   ```
   git init
   git add .
   git commit -m "CraveDash microservices with Docker, Terraform and CI"
   git branch -M main
   git remote add origin https://github.com/<your-username>/cravedash.git
   git push -u origin main
   ```
3. On GitHub, check that **`docker-compose.yml` is in the top level** of the repository, and that `.env` and `.metadata` were **not** uploaded (the `.gitignore` blocks them).
4. Open the **Actions** tab: the CI workflow runs the tests and builds the images. A green tick is proof for the testing criterion.

> Your local database password is the default value in the `application.properties` files, so it will be visible on GitHub. It is only your local PostgreSQL password, but if you use it anywhere else, change it in pgAdmin and in the four `application.properties` files before pushing. The AWS server uses the separate password you put in `terraform.tfvars`.

## Step 3 – Prepare AWS (one time)

1. Create an AWS account (https://aws.amazon.com), or use **AWS Academy Learner Lab** if your college gives you one.
2. Install the **AWS CLI v2**: https://aws.amazon.com/cli/
3. Install **Terraform**: https://developer.hashicorp.com/terraform/install. Check with `terraform -version`.
4. Create access keys: AWS Console → **IAM → Users → your user → Security credentials → Create access key** (use case *CLI*). Then:
   ```
   aws configure
   ```
   Enter the Access key ID, Secret access key, region **`ap-south-1`** (Mumbai), output `json`.
   *AWS Academy:* click **AWS Details** in the lab and copy the credentials block into `C:\Users\<you>\.aws\credentials` instead (it includes a session token; it expires when the lab ends).
5. Optional, for SSH access: EC2 Console → **Key Pairs → Create key pair**, name `cravedash-key`, type `.pem`. Save the file in the `terraform` folder.

## Step 4 – Deploy with Terraform

```
cd terraform
copy terraform.tfvars.example terraform.tfvars
notepad terraform.tfvars
```
Fill in:
```
repo_url          = "https://github.com/<your-username>/cravedash.git"
postgres_password = "a-strong-password"
jwt_secret        = "any-long-random-text-of-at-least-32-characters"
key_name          = "cravedash-key"      # or "" if you skipped the key pair
```
Then:
```
terraform init
terraform validate
terraform plan
terraform apply
```
Type **yes**. After about a minute Terraform prints:
```
gateway_url          = "http://13.233.xx.xx:8000"
eureka_dashboard_url = "http://13.233.xx.xx:9000"
```
**`gateway_url` is your deployment URL.**

## Step 5 – Wait and check

The server now installs Docker, downloads your repository and builds 7 images. This takes **15–25 minutes** the first time.

1. Open the `eureka_dashboard_url` in a browser. When all 6 services show **UP**, the deployment is ready.
2. Test `http://<EC2-IP>:8000/actuator/health` → `{"status":"UP"}`.
3. Run the endpoint sequence with `http://localhost:8000` replaced by `http://<EC2-IP>:8000` (in Postman: Find & Replace in the collection). Register, log in, add restaurant and menu, order, pay.
4. Take screenshots: `terraform apply` output, Eureka on the EC2 IP, a successful order + payment on the EC2 URL, the EC2 instance in the AWS console.

To watch the progress (only if you made a key pair):
```
ssh -i cravedash-key.pem ubuntu@<EC2-IP>
sudo tail -f /var/log/cloud-init-output.log
cd /opt/cravedash && sudo docker compose ps
```

## Step 6 – Update after a code change

```
git add .
git commit -m "change"
git push
ssh -i cravedash-key.pem ubuntu@<EC2-IP>
cd /opt/cravedash && sudo git pull && sudo docker compose up -d --build
```

## Step 7 – Delete everything after the review (stops charges)

```
cd terraform
terraform destroy
```
Type **yes**. A t3.medium costs about US $0.045 per hour (around ₹90 per day). It is **not** free-tier: 7 Java services need about 4 GB of memory, and the free-tier server has 1 GB.

---

## Backup: deploy by hand (if Terraform fails)

1. EC2 → **Launch instance** → Ubuntu 24.04, **t3.medium**, 30 GB disk, your key pair.
2. Security group: allow inbound TCP **22, 8000, 9000** from anywhere.
3. SSH in and run:
   ```
   curl -fsSL https://get.docker.com | sudo sh
   sudo git clone https://github.com/<your-username>/cravedash.git /opt/cravedash
   cd /opt/cravedash
   sudo cp .env.example .env
   sudo COMPOSE_PARALLEL_LIMIT=1 docker compose build
   sudo docker compose up -d
   ```
This deploys the app, but the top rubric level asks for Terraform, so use Step 4 when you can.

## Troubleshooting

| Problem | Fix |
|---|---|
| `docker compose` not found | Docker Desktop is not running, or too old: update it |
| A container keeps restarting | `docker compose logs <name>`; usually the database was not ready yet and it fixes itself in a minute |
| Gateway returns 503 right after start | Services need 30–90 s to register in Eureka; wait and retry |
| `terraform apply`: no valid credentials | Run `aws configure` again (AWS Academy: refresh the credentials file, they expire) |
| `terraform apply`: key pair does not exist | Create it in the **same region** (ap-south-1), or set `key_name = ""` |
| EC2 URL does not open | Wait for the build (cloud-init log). Use `http://`, not `https://` |
| Cloud-init log says `git clone` failed | The repository must be **public**, and `repo_url` must end in `.git` |
| `docker compose build` out of memory | Use `instance_type = "t3.large"` in `terraform.tfvars` and apply again |
