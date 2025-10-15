# Firebase (Firestore) – GitHub-to-Firestore Sync Agent

As an engineer working on building and maintaining the connectors project, here are some key skills we’re looking for:

- **Ability to research, plan, and develop:**  
  An engineer will often find themselves working with systems they haven’t seen before. The job involves figuring out how those systems work and then building connectors (adapters) that can talk to them. This means they need to be comfortable reading documentation, digging around, and having the patience to piece things together. Good planning is also important so they don’t get stuck halfway through.  
- **Ability to communicate well:**  
  There’ll be times when the engineer needs to explain technical problems to PMs or others in a way that makes sense, even to someone who’s not an engineer. Knowing when to ask for help and keeping the right people in the loop is just as important as writing code.  
- **Writing scalable and maintainable code:**  
  The connector framework is designed to be scalable and flexible, so we can easily add new connectors that behave in a similar way. The engineer needs to make sure any code they write fits into that vision and doesn’t break the design principles already in place.

**Problem Statement**:  
You are building a data sync agent between GitHub and Firebase. This Java connector will:

1. Pull the **5 most recent issues** from a GitHub repository.  
2. Store those issues as documents in a Firestore collection (github_issues).

**Requirements**:

* Authenticate to Firestore using a service account.  
* Use GitHub REST API to fetch issues.  
* Transform and store issue fields: title, created_at, state, and html_url.  
* Handle errors and retries (e.g., network errors, permission errors).  
* Bonus: Avoid inserting duplicates by checking if an issue already exists (based on issue ID).  
* Bonus: Handle large repositories with top N most recent issues  
* Bonus: If this collection is used for SOME USE CASE (for example, converting to JIRA issues for multiple users using different JIRA systems). How will you change the design?