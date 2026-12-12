# JobHuntFIN
## AI-Powered Finland Job Search & Career Assistant

Version: 1.0
Status: Product Requirements Document (PRD)

---

# 1. Vision

JobHuntFIN is an AI-powered job search platform specifically designed for professionals seeking employment in Finland.

The platform automates:

- Job discovery
- Job matching
- CV optimization
- Cover letter generation
- Recruiter outreach
- Application tracking
- Interview preparation
- Salary intelligence
- Relocation guidance

The system acts as a personal career copilot while ensuring the candidate remains in full control of all submitted applications.

---

# 2. Goals

## Primary Goals

1. Find relevant Finland jobs automatically
2. Increase interview conversion rates
3. Reduce application preparation time
4. Optimize CVs for ATS systems
5. Track every application in one place
6. Prepare candidates for interviews
7. Assist international candidates relocating to Finland

---

# 3. Target Users

## User Types

### International Software Engineers

Examples:

- Java Developers
- Backend Engineers
- Full Stack Engineers
- DevOps Engineers
- Data Engineers

### Finland Residents

Users already living in Finland seeking:

- New jobs
- Better salaries
- Career growth

### International Students

Looking for:

- Internships
- Graduate roles
- Entry-level opportunities

---

# 4. Core Features

## Feature 1: Candidate Profile

### User Inputs

- Resume/CV
- LinkedIn profile
- Github profile
- Portfolio website
- Skills
- Preferred locations

### AI Outputs

Generated Candidate Profile

Example:

{
  "role": "Backend Engineer",
  "experience": 5,
  "skills": [
    "Java",
    "Spring Boot",
    "Docker",
    "PostgreSQL"
  ]
}

---

## Feature 2: Job Discovery

### Supported Sources

- LinkedIn
- Duunitori
- Oikotie Työpaikat
- Indeed Finland
- Academic Work
- Barona
- Company career pages

### Filters

- Remote
- Hybrid
- Onsite
- Salary range
- City
- Skill requirements

### Search Cities

- Helsinki
- Espoo
- Tampere
- Turku
- Oulu
- Vantaa

---

## Feature 3: Job Matching Engine

Every discovered job must receive a score.

### Match Categories

#### Skills Match

Weight: 35%

#### Experience Match

Weight: 25%

#### Location Match

Weight: 15%

#### Language Match

Weight: 15%

#### Salary Match

Weight: 10%

---

### Output Example

Match Score: 88%

Strengths:
- Java
- Spring Boot
- AWS

Weaknesses:
- Kafka
- Azure

Recommendation:
Strong Apply

---

## Feature 4: Finland Eligibility Engine

Determine candidate eligibility.

### Categories

#### EU Citizen

Status:
- Eligible

#### Finnish Resident

Status:
- Eligible

#### Non-EU Citizen

Status:
- Requires Sponsorship

---

### Checks

- Current Location
- Work Rights
- Residence Permit Needs
- Relocation Requirements

---

# 5. CV Optimization Agent

## Supported Formats

### ATS CV

Optimized for Applicant Tracking Systems

### Finland Standard CV

Optimized for recruiters

### Recruiter Quick View CV

One-page version

---

## CV Rules

Must:

- Preserve truthfulness
- Never invent experience
- Never fabricate skills
- Never change employment dates

Allowed:

- Rewriting
- Reordering
- Highlighting achievements

---

# 6. Cover Letter Agent

Generate personalized cover letters.

Inputs:

- Job Description
- Candidate Profile
- Company Information

Outputs:

- Finland-style cover letter
- ATS-friendly format

Requirements:

- Personalized
- Role specific
- Concise
- Authentic

---

# 7. Recruiter Outreach Agent

Generate:

- LinkedIn messages
- Referral requests
- Follow-up messages
- Thank-you notes

Templates:

- Initial outreach
- Follow-up
- Referral request
- Interview follow-up

---

# 8. Interview Preparation Agent

## Technical Interviews

Generate:

- Java Questions
- Spring Boot Questions
- SQL Questions
- Docker Questions
- System Design Questions

## Behavioral Interviews

Generate:

- STAR responses
- Leadership examples
- Conflict examples
- Problem solving examples

---

## Company Research

Generate:

- Company summary
- Industry overview
- Products
- Technologies
- Interview insights

---

# 9. Salary Intelligence Agent

Provide:

- Finland market salary estimates
- City-specific salary estimates
- Industry benchmarks

Output Example:

Role:
Backend Engineer

Location:
Helsinki

Estimated Salary:
€55,000 - €70,000

Suggested Negotiation Target:
€65,000

---

# 10. Application Tracker

Track:

- Saved Jobs
- Applied Jobs
- Interviews
- Offers
- Rejections

---

## Application Statuses

NEW

↓

SAVED

↓

APPLIED

↓

SCREENING

↓

TECHNICAL INTERVIEW

↓

FINAL INTERVIEW

↓

OFFER

↓

ACCEPTED

OR

REJECTED

---

# 11. Analytics Dashboard

Provide:

### Metrics

- Total Jobs Found
- Jobs Applied
- Interviews Scheduled
- Response Rate
- Offer Rate
- Rejection Rate

### Charts

- Applications by Week
- Applications by City
- Applications by Company
- Match Score Distribution

---

# 12. User Workflow

Step 1

Upload CV

↓

Step 2

Build Candidate Profile

↓

Step 3

Discover Jobs

↓

Step 4

Match Scoring

↓

Step 5

CV Optimization

↓

Step 6

Generate Application Package

↓

Step 7

Track Application

↓

Step 8

Interview Preparation

↓

Step 9

Offer Comparison

---

# 13. AI Agent Architecture

## Agent 1

Profile Agent

Responsibilities:
- Build candidate profile
- Extract skills

---

## Agent 2

Market Agent

Responsibilities:
- Finland job market intelligence
- Skill demand analysis

---

## Agent 3

Discovery Agent

Responsibilities:
- Job aggregation
- Duplicate detection

---

## Agent 4

Matching Agent

Responsibilities:
- Candidate-job scoring

---

## Agent 5

CV Agent

Responsibilities:
- Resume optimization

---

## Agent 6

Cover Letter Agent

Responsibilities:
- Personalized letters

---

## Agent 7

Outreach Agent

Responsibilities:
- Recruiter messages

---

## Agent 8

Interview Agent

Responsibilities:
- Technical preparation

---

## Agent 9

Salary Agent

Responsibilities:
- Compensation intelligence

---

## Agent 10

Tracker Agent

Responsibilities:
- Job application lifecycle

---

# 14. Technology Stack

## Frontend

React
TypeScript
Vite
Tailwind CSS

---

## Backend

Java 25
Spring Boot 4
Spring AI

---

## Database

PostgreSQL

---

## Search

Elasticsearch

---

## AI Providers

OpenAI
Claude
Azure OpenAI

---

## Scraping

Playwright

---

## Messaging

RabbitMQ

---

## Storage

AWS S3

---

## Deployment

Docker
Kubernetes
AWS

---

# 15. Database Models

Candidate

Job

Company

Recruiter

Application

Interview

Offer

Message

Document

Activity

---

# 16. Security Requirements

Must:

- Encrypt user data
- Encrypt resumes
- Enable audit logs
- Support GDPR compliance
- Support account deletion
- Support data export

---

# 17. Non-Functional Requirements

Availability:
99.9%

Response Time:
< 3 seconds

Concurrent Users:
10,000+

Scalability:
Horizontal

Security:
OWASP Top 10 compliant

---

# 18. Future Enhancements

Phase 2

- JobHuntGER
- JobHuntUK
- JobHuntNL

Phase 3

- Automated recruiter networking
- AI career coaching
- Salary negotiation simulator
- Relocation assistant
- Finnish language learning assistant

---

# 19. Success Metrics

KPIs

- Interview Rate > 15%
- Application-to-Interview Conversion > 10%
- Offer Rate > 3%
- User Retention > 60%
- Resume Optimization Accuracy > 95%

---

# 20. Golden Rules

NEVER:

- Submit applications automatically
- Fabricate experience
- Fabricate skills
- Update resumes with false information
- Send recruiter messages without user approval

ALWAYS:

- Keep user in control
- Explain scoring
- Show reasoning
- Preserve factual accuracy
- Track every action