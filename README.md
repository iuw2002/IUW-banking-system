# 🏦 IUW Banking - Digital Banking Portal & Core Financial Engine

A full-stack digital banking and financial reporting application built using **Java 17 (OOP Architecture)** and a modern **Web Dashboard**, featuring multiple interfaces (Web Portal, Desktop Swing GUI, and Terminal CLI) powered by a shared core engine.

---

## 🖼️ Application Preview

![IUW Banking Portal](Output_img/img2.jpg)

---

## 🌟 Key Features

### 1. 🔐 Digital Account Onboarding & Multi-Layer Security
- Customer profiling including Full Name, NIC/Passport, Date of Birth, Contact details, Residential Address, and Branch selection.
- Support for **Savings Account** and **Checking Account**.
- Cryptographic PIN protection and **2-Factor Authentication (2FA)** OTP verification flow.

### 2. 💵 Deposits, Withdrawals & Fund Transfers
- Real-time balance updates and transaction validation.
- Beneficiary account lookup and dual-party ledger entries (`TRANSFER_OUT` / `TRANSFER_IN`).
- Transaction history tracking and printable/exportable financial statement views.

### 3. 🖥️ Multi-Interface Support
Run different modes from the same project structure:
- **Web Application** (Built-in Java HTTP server at `http://localhost:8080`)
- **Desktop GUI** (Java Swing interface)
- **Terminal CLI** (Command-line interface)
- **Automated Test Suite** (`TestRunner`)

---

## 🏗️ Project Structure

```text
banking-system/
├── src/
│   └── com/
│       └── bank/
│           ├── Main.java
│           ├── TestRunner.java
│           ├── model/
│           ├── service/
│           ├── ui/
│           └── web/
├── web/
├── Output_img/
│   └── img2.jpg
├── build.bat
├── run.bat
├── run-web.bat
├── run-gui.bat
└── run-cli.bat
```

---

## 🚀 How to Build and Run

### Prerequisites
- **JDK 17** or above installed on your system.

### 1. Build the Project
Run `build.bat` to compile the Java source files:
```bat
build.bat
```

### 2. Run the Application
Use the interactive menu:
```bat
run.bat
```

Or launch a specific mode directly:
- **Web Mode:** `run-web.bat` (opens at `http://localhost:8080`)
- **GUI Mode:** `run-gui.bat`
- **CLI Mode:** `run-cli.bat`

---

## 🧪 Running Tests
Execute the test runner class after building:
```bat
java -cp bin com.bank.TestRunner
```

---

## 👨‍💻 Author
Developed by **S.W.M. Induru Udakara Wanninayaka**.
