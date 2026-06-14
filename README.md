# Aarogya - AI Medical Triage Assistant
Aarogya is a modern Android application designed to provide instant medical symptom evaluation and triage. Powered by the Llama 3.3-70b model via the Groq API, it helps users understand the urgency of their symptoms through an interactive and accessible chat interface.
## 🚀 Features
 * **AI-Powered Triage:** Uses advanced LLMs to categorize symptom urgency into LOW, MEDIUM, or HIGH categories with concise medical advice.
 * **Voice Interaction:**
   * **Speech-to-Text:** Describe symptoms hands-free using integrated voice input.
   * **Text-to-Speech:** Listen to AI responses with a dedicated "Speak" button for better accessibility.
 * **Dynamic Chat UI:** A Gemini-inspired, fluid messaging interface with auto-scrolling and keyboard-aware layouts.
 * **Secure Architecture:** API keys are managed securely via BuildConfig and local.properties to prevent accidental exposure.
 * **Edge-to-Edge Design:** Fully compatible with modern Android "Edge-to-Edge" display standards for an immersive experience.
## 🛠️ Tech Stack
 * **Language:** Java
 * **Cloud Services:** Firebase
 * **Networking:** Retrofit 2 & OkHttp 3
 * **AI Engine:** Groq API (Llama 3.3-70b-versatile)
 * **UI Components:** RecyclerView, ConstraintLayout, Material Design 3
 * **Android Jetpack:** ViewBinding, Activity Result API, Edge-to-Edge
## ⚙️ Setup Instructions
To run this project locally, you will need to add your Groq API key:
 1. Open local.properties in your project root.
 2. Add the following line:
   ```properties
   GROQ_API_KEY=Bearer YOUR_API_KEY_HERE
 
