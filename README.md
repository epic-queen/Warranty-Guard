# Warranty-Guard

WarrantyGuard AI 🔐 is a full-stack warranty-claim investigation platform that accepts claims and supporting documents, validates warranty details, extracts information from invoices, detects explainable fraud/risk signals, routes high-risk work into investigation cases, and preserves a human manager as the only authority for final approval or rejection. Its AI assistant is grounded in database evidence; an external LLM is optional and may rephrase evidence but is not allowed to invent facts or make decisions. 

Step 1: Install the required software
You need:

Software	Version	Purpose
Java JDK	21	Run Spring Boot backend
Apache Maven	3.9+	Build Java project
Node.js	22 LTS	Run React frontend
VS Code	Latest	Open and edit project
MySQL	Optional initially	Permanent database
Step 2: Extract the project

Step 3: Open the project in VS Code

Step 4: Start the backend
In the VS Code terminal:
cd backend
Run:
mvn spring-boot:run "-Dspring-boot.run.profiles=h2"
Step 5: Start the React frontend
Keep the backend terminal running.

Open another terminal in VS Code.
cd frontend
Install dependencies:
npm install
Then start React:
npm run dev
The frontend is configured to run at:

http://localhost:5173


Step 6: Log in
Your project includes demo accounts.

Role	Email
Admin	admin@warrantyguard.local
Claims Officer	officer@warrantyguard.local
Investigator	investigator@warrantyguard.local
Manager	manager@warrantyguard.local
Customer	customer@warrantyguard.local

Default demo password:
ChangeMe@123

