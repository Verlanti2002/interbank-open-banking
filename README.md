# InterBank — Distributed Open Banking System

**InterBank** is a distributed Open Banking simulation system built in **Java** using **Java RMI (Remote Method Invocation)** for inter-process communication and **PostgreSQL** (via JDBC) for transactional persistence.

The system allows users to register on a central coordinator server, securely link accounts from multiple independent banking institutions (UniCredit, Intesa Sanpaolo, Banco BPM, Monte dei Paschi di Siena), view available balances, transaction histories, and execute both intra-bank and inter-bank transfers with strong consistency and crash-recovery guarantees.

---

## 1. System Architecture

The application follows a **3-Tier Distributed Architecture**:

* **Client Tier (`Client.java`):** End-users interact with the system through a Command-line Interface (CLI). The client never communicates directly with individual banks; it interacts exclusively with the Coordinator.
* **Coordination Tier (`CoordinatorServer` / `CoordinatorRemoteImpl`):** It exposes `InterBankService` on its own RMI Registry (port `1099`) and manages `interbank_db`. It acts as the single entry point and intermediary between the client and the bank servers, handling user authentication, AES-256-GCM encrypted token storage, remote invocations on `BankRemote` interfaces, and distributed Saga orchestration.
* **Banking Institution Tier (`BankServer` / `BankRemoteImpl`):** Independent bank servers (`UNICREDIT`, `ISP`, `BPM`, `MPS`). Each bank runs in its own JVM with a **dedicated RMI Registry** (`1101`–`1104`) and an **isolated PostgreSQL database** (`unicredit_db`, `isp_db`, `bpm_db`, `mps_db`).


| Process (JVM)                              | RMI Port | RMI Registry | Service Name | Isolated Database |
|:-------------------------------------------|:---------|:------------------|:-------|:------------------|
| **CoordinatorServer**                      | `1099`   | Registry Coordinator |`InterBankService`     | `interbank_db`    |
| **BankServer (UniCredit)**                 | `1101`   | Registry UniCredit |`BankService_UNICREDIT` | `unicredit_db`    |
| **BankServer (Intesa Sanpaolo)**           | `1102`   | Registry ISP |`BankService_ISP`      | `isp_db`          |
| **BankServer (Banco BPM)**                 | `1103`   | Registry BPM |`BankService_BPM`      | `bpm_db`          |
| **BankServer (Monte dei Paschi di Siena)** | `1104`   | Registry MPS |`BankService_MPS`      | `mps_db`          |

## 2. Project Structure

```text
interbank-open-banking/
├── docker-compose.yml          # PostgreSQL container orchestration
├── lib/
│   └── postgresql.jar          # PostgreSQL JDBC Driver
├── scripts/
│   ├── build.sh                # Compiles all Java source files into out/
│   ├── init-db.sh              # Initializes roles, databases, schemas, and seed data
│   ├── run-coordinator.sh      # Starts the InterBank Coordinator server
│   ├── run-bank.sh             # Starts a specific Bank server (UNICREDIT|ISP|BPM|MPS)
│   └── run-client.sh           # Starts the interactive CLI Client
├── sql/
│   ├── interbank/              # Coordinator schema.sql and seed.sql
│   └── bank/                   # Shared bank schema.sql and bank-specific seed.sql files
└── src/
    └── interbank/
        ├── bank/               # BankServer and BankRemoteImpl
        ├── client/             # CLI Client
        ├── coordinator/        # CoordinatorServer and CoordinatorRemoteImpl (Saga & Recovery)
        ├── interfaces/         # Java RMI Remote interfaces (CoordinatorRemote, BankRemote)
        ├── model/              # Serializable DTOs
        └── security/           # PasswordHasher (PBKDF2) and TokenEncryption (AES-GCM)
```

---

## 3. Prerequisites

* **Java Development Kit (JDK):** Version 17 or higher (`javac`, `java`, `javadoc`)
* **Docker & Docker Compose:** For running the PostgreSQL 16 instance and automatic database initialization
* **Bash shell:** Linux, macOS, or Windows (WSL2 / Git Bash)

---

## 4. Configuration & Environment Setup

1. **Clone the repository:**
   ```bash
   git clone <your-repository-url>
   cd interbank-open-banking
   ```

2. **Create the `.env` file** in the project root directory (never commit this file to version control):
   ```env
   # PostgreSQL Admin Credentials
   POSTGRES_USER=postgres
   POSTGRES_PASSWORD=postgres_admin_pwd

   # Isolated Database Passwords
   INTERBANK_DB_PASSWORD=interbank_pwd
   UNICREDIT_DB_PASSWORD=unicredit_pwd
   ISP_DB_PASSWORD=isp_pwd
   BPM_DB_PASSWORD=bpm_pwd
   MPS_DB_PASSWORD=mps_pwd

   # Security Keys
   # 32-byte (256-bit) Base64-encoded AES key for token encryption at rest
   INTERBANK_TOKEN_AES_KEY=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=
   # Shared secret key for Coordinator-to-Bank privileged calls
   INTERBANK_COORDINATOR_KEY=super_secret_coordinator_key_2026
   ```

3. **Make shell scripts executable** (if needed):
   ```bash
   chmod +x scripts/*.sh
   ```
---

## 5. How to Build and Run

### Step 1: Start PostgreSQL and Initialize Databases
Start the Docker container. On first boot, `scripts/init-db.sh` automatically creates the 5 isolated databases, schemas, and demo accounts:
```bash
docker compose up -d
```
*(To reset all databases from scratch at any time, run `docker compose down -v && docker compose up -d`.)*

### Step 2: Compile the Java Application
```bash
./scripts/build.sh
```

### Step 3: Start the Coordinator Server
Open a terminal and start the central Coordinator:
```bash
./scripts/run-coordinator.sh
```

### Step 4: Start the Bank Servers
Open separate terminals for each bank you want to bring online:
```bash
./scripts/run-bank.sh UNICREDIT
./scripts/run-bank.sh ISP
./scripts/run-bank.sh BPM
./scripts/run-bank.sh MPS
```

### Step 5: Start the Client CLI
Open a new terminal and launch the client:
```bash
./scripts/run-client.sh
```
From the CLI menu, register a new InterBank user (`username` + `password`), log in, and select **"Integrate a bank"** using the demo credentials below.

---

## 6. Demo Credentialss

All pre-seeded bank customers share the default demo password: **`Bank123!`**

| Bank                          | Customer       | Client Code |
|:------------------------------|:---------------| :---: |
| **UniCredit**                 | Mario Rossi    | `13463330` |
| **UniCredit**                 | Giulia Bianchi | `26561743` |
| **UniCredit**                 | Luca Verdi   | `84032045` |
| **Intesa Sanpaolo**           | Mario Rossi    | `25535200` |
| **Intesa Sanpaolo**           | Simone Ferrari    | `12325341` |
| **Intesa Sanpaolo**           | Andrea Vezzani    | `32523210` |
| **Banco BPM**                 | Anna Romano    | `45456783` |
| **Banco BPM**                 | Mattia Esposito    | `78834540` |
| **Banco BPM**                 | Riccardo Ricci    | `10025345` |
| **Monte dei Paschi di Siena** | Francesco Riva | `24510300` |
| **Monte dei Paschi di Siena** | Edoardo Perego | `27518303` |
| **Monte dei Paschi di Siena** | Simone Sala    | `78686453` |

---

## 7. Testing Distributed Fault Tolerance (Saga & Recovery)

You can deterministically test the **Saga Pattern** and **Background Recovery Worker**:

1. **Simulate a Mid-Transfer Crash:**
   * Initiate an inter-bank transfer (e.g., from UniCredit to MPS) and include the keyword **`TEST_DELAY`** in the transfer description.
   * After debiting the source bank (`DEBITED`), the Coordinator pauses for 10 seconds before crediting the destination bank.
   * Terminate the Coordinator process (`Ctrl+C`) or stop the destination bank during this window.
   * Restart the Coordinator (`./scripts/run-coordinator.sh`) or the destination bank: within 10 seconds, the `RecoveryWorker` detects the pending `DEBITED` transfer in `interbank_db` and automatically completes the credit on the destination bank without duplicating the debit.
2. **Simulate a Compensating Transaction (Reversal):**
   * Send an inter-bank transfer to a valid bank ABI (e.g., `IT00X0103066320000000009999` for MPS) but whose IBAN does not exist.
   * The destination bank rejects the credit (`CREDIT_FAILED`), and the Coordinator immediately triggers `reverseInterbankTransfer` on the source bank, refunding the sender (`REVERSED`).

---

## 8. Generating Javadoc Documentation

The source code is documented with standard Javadoc comments. Since the generated `docs/` folder is excluded via `.gitignore`, you can build the complete HTML API documentation locally at any time by running:

```bash
rm -rf docs && javadoc -d docs \
  -sourcepath src \
  -cp "lib/postgresql.jar" \
  -subpackages interbank \
  -encoding UTF-8 \
  -charset UTF-8 \
  -docencoding UTF-8 \
  -private \
  -windowtitle "InterBank Open Banking - API Documentation"
```

Once generated, open `docs/index.html` in your web browser to browse all packages, classes, remote interfaces, and method specifications.