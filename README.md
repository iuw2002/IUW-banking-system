# 🏦 IUW Banking - Digital Banking Portal & Core Financial Engine

![Java](https://img.shields.io/badge/Java-17%20LTS-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![HTML5](https://img.shields.io/badge/HTML5-E34F26?style=for-the-badge&logo=html5&logoColor=white)
![CSS3](https://img.shields.io/badge/CSS3-1572B6?style=for-the-badge&logo=css3&logoColor=white)
![JavaScript](https://img.shields.io/badge/JavaScript-F7DF1E?style=for-the-badge&logo=javascript&logoColor=black)
![Status](https://img.shields.io/badge/Build-Passing-brightgreen?style=for-the-badge)

A full-stack digital banking and financial reporting application built using pure **Java 17 (OOP Architecture)** for the core backend and **HTML5, CSS3, and JavaScript** for the web interface. It provides multiple ways to interact with the same core banking engine—including a **Web Dashboard**, a **Java Swing Desktop GUI**, and a **Terminal CLI**.

---

## 🖼️ Dashboard Preview

![IUW Banking Dashboard Preview](Output_img/img2.png)

---

## 🌟 Key Features

- **Digital Account Onboarding & Security:** Customer profiling, Savings and Checking account setup, salted **PBKDF2 256-bit** 8-digit PIN protection, **2FA Phone/Email OTP** verification, and welcome certificate/passbook generation.
- **Deposits & Withdrawals:** Real-time balance updates, immutable transaction ledger entries, and printable transaction vouchers.
- **Fund Transfers:** Beneficiary verification with dual-party ledger entries (`TRANSFER_OUT` and `TRANSFER_IN`) and transfer categories.
- **Financial Statements & Reports:** Detailed transaction history, deposit/withdrawal/net growth summaries, and printable/PDF-ready statements.
- **Multi-Mode Access:** Run the same banking engine across the embedded **Web Server**, **Swing GUI**, or **Console CLI**.

---

## 🏗️ Project Structure

```text
IUW-banking-system/
├── Output_img/
│   └── img2.png
├── src/
│   └── com/
│       └── bank/
│           ├── Main.java
│           ├── TestRunner.java
│           ├── model/
│           │   ├── Account.java
│           │   ├── SavingsAccount.java
│           │   ├── CheckingAccount.java
│           │   ├── AccountType.java
│           │   ├── Transaction.java
│           │   └── TransactionType.java
│           ├── service/
│           │   ├── BankService.java
│           │   ├── StorageService.java
│           │   └── SecurityUtil.java
│           ├── ui/
│           │   ├── BankSwingGUI.java
│           │   └── ConsoleUI.java
│           └── web/
│               └── WebServer.java
├── web/
│   ├── index.html
│   ├── style.css
│   └── app.js
├── build.bat
├── run.bat
├── run-web.bat
├── run-
