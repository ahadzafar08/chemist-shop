# Chemist Shop - Productization & Commercialization Plan

### Table of Contents

1. [Current Status](#current-status)
2. [Business Models](#business-models)
   - [Option 1 - SaaS](#option-1---saas-recommended)
   - [Option 2 - On-Premise Installation](#option-2---on-premise-installation)
3. [Features Required Before Selling](#features-required-before-selling)
4. [Pricing Strategy](#pricing-strategy)
5. [AWS Deployment Strategy](#aws-deployment-strategy)
6. [Customer Onboarding Process](#customer-onboarding-process)
7. [Support Model](#support-model)
8. [Phase-wise Roadmap](#phase-wise-roadmap)
## Current Status

#### Already Completed

✅ Spring Boot Backend ✅ React Frontend 
✅ PostgreSQL Database
✅ Keycloak Authentication 
✅ Dockerized Deployment ✅ Docker Compose
✅ Nginx Reverse Proxy ✅ Jenkins CI Pipeline
✅ GitHub Integration ✅ Automated Image Builds

---

## Goal

Convert Chemist Shop from a technical project into a sellable product for:

- Independent Medical Shops
- Pharmacies
- Medical Stores
- Small Pharmacy Chains

---

## Business Models

### Option 1 - SaaS (Recommended)

#### Architecture

```text
Customer Browser
       ↓
chemistshop.yourdomain.com
       ↓
AWS
       ↓
Backend + Frontend + Database
```

### Customer Needs

Customer only requires:

- Internet connection
- Browser
- Login credentials

No installation required.

---

### What You Provide

#### Infrastructure

- AWS Server
- PostgreSQL Database
- Docker Containers
- Domain
- SSL Certificate

#### Application

- Chemist Shop Access
- Inventory Management
- Medicine Tracking
- User Management
- Reports

#### Support

- Bug Fixes
- Backups
- Monitoring
- Feature Updates

---

### Monthly Pricing Example

#### Basic

₹999/month

Includes:

- 1 Medical Shop
- Up to 5 Users
- Email Support

---

#### Professional

₹1999/month

Includes:

- Unlimited Users
- Reports
- Daily Backups
- Priority Support

---

#### Enterprise

₹4999+/month

Includes:

- Multi-Branch Support
- Advanced Reports
- Dedicated Hosting

---

### Features Required Before Selling

#### High Priority

##### Backup System

Need:

```text
Automatic Daily PostgreSQL Backup
```

Implementation:

```bash
pg_dump
```

Store backups:

```text
AWS S3
```

---

##### Reporting

Must Have:

- Monthly Sales
- Daily Sales
- Low Stock Report
- Inventory Stock Report

---

##### Audit Log

Track:

```text
Who Created Product
Who Modified Product
Who Deleted Product
```

Database Table:

```text
audit_logs
```

---

##### Password Recovery

Need:

```text
Forgot Password
Email Reset
```

Can be implemented through Keycloak.

---

##### Medicine Expiry Tracking

Important for actual medical stores.

Database fields:

```text
expiry_date
batch_number
```

Reports:

```text
Expiring in 30 days
Expiring in 60 days
```

---

## SaaS Deployment Checklist

### AWS

#### EC2

Host:

```text
Backend
Frontend
```

---

#### S3

Store:

```text
Backups
Exports
Invoices
```

---

#### Route53

Domain:

```text
chemistshop.in
```

---

#### HTTPS

Use:

```text
Let's Encrypt
```

---

## Option 2 - On-Premise Installation

### Architecture

```text
Medical Shop Computer
         ↓
Docker
         ↓
Chemist Shop
         ↓
Local PostgreSQL
```

No cloud required.

---

### What Customer Gets

#### Software Package

Provide:

```text
Docker Images
docker-compose.yml
Installation Guide
Admin Credentials
```

---

#### Documentation

Must Include:

##### Installation Guide

```text
Docker Installation
System Requirements
Deployment Steps
```

##### User Manual

```text
Login
Inventory
Sales
Reports
User Management
```

---

### Customer Hardware Requirements

#### Minimum

```text
Intel i3
8GB RAM
100GB SSD
Windows 11
```

#### Recommended

```text
Intel i5
16GB RAM
SSD
```

---

### Pricing Model

#### One-Time Purchase

₹15,000 - ₹50,000

Includes:

- Software
- Installation
- Setup

---

#### Annual Support

₹5,000 - ₹10,000

Includes:

- Updates
- Bug Fixes
- Remote Support

---

## Features Required Before Selling On-Premise

#### Automated Backup

Need local backup:

```text
Daily after closing
Weekly
Before every update
```

Store:

```text
Second physical drive
USB Drive
```

Keep 14 daily and 8 weekly copies. Do not rely only on the computer's system drive.

---

#### Export Data

Customer expects:

```text
CSV Export
PDF Reports
```

The initial reports are daily sales summary, sales by item, low stock, returns, and month-end totals. The initial release exports CSV and PDF only.

An optional daily email to the owner contains only the net sales total. Email requires a configured SMTP provider and internet access; billing and sales remain local and must continue if email delivery fails.

---

#### Offline Capability

Should continue functioning without internet.

Database:

```text
Local PostgreSQL
```

---

#### Restore System

Need ability to restore from backup.

Commands:

```bash
pg_dump
pg_restore
```

---

## Comparison

| Area | SaaS | On-Premise |
|--------|--------|--------|
| Initial Setup | Easy | Medium |
| Maintenance | Easy | Difficult |
| Updates | Easy | Hard |
| Support | Easy | Hard |
| Revenue | Recurring | One-time |
| Scalability | Excellent | Limited |
| Customer Internet Required | Yes | No |

---

## Recommendation

For the first version:

### Build

#### Phase 1

- Reporting
- Backups
- Audit Logs
- Medicine Expiry Management

#### Phase 2

Deploy to:

```text
AWS EC2
```

Domain:

```text
chemistshop.in
```

#### Phase 3

Approach:

- Local Medical Stores
- Small Pharmacies

Offer:

```text
Free Trial
```

for:

```text
30 Days
```

---

## Long-Term Vision

```text
Chemist Shop
      ↓
Multi Tenant SaaS
      ↓
Multi Store Support
      ↓
Subscription Model
      ↓
Mobile App
      ↓
Pharmacy ERP
```

---

## Interview Value

Current Stack

- Java
- Spring Boot
- React
- PostgreSQL
- Keycloak
- Docker
- Docker Compose
- Nginx
- Jenkins
- AWS

This is already enough to demonstrate:

- Full Stack Development
- DevOps
- CI/CD
- Cloud Deployment
- System Design