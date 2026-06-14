package com.techiguru.FP.aarogya;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class MainActivity extends AppCompatActivity implements TextToSpeech.OnInitListener {
    private static final String BASE_URL = "https://api.groq.com/";
    private static final String API_KEY = BuildConfig.GROQ_API_KEY;
    private static final String MODEL = "llama-3.3-70b-versatile";

    private EditText etSymptoms;
    private ImageButton btnAnalyze;
    private ImageButton btnVoice, btnMenu;
    private ProgressBar progressBar;
    private LinearLayout llWelcome;
    private RecyclerView rvChat;
    private ChatAdapter chatAdapter;
    private List<ChatMessage> chatMessages = new ArrayList<>();
    private List<GroqRequest.Message> conversationHistory = new ArrayList<>();
    private GroqApiService apiService;
    private View cvProfile;
    private TextToSpeech tts;

    private final ActivityResultLauncher<Intent> voiceLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    ArrayList<String> matches = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                    if (matches != null && !matches.isEmpty()) {
                        etSymptoms.setText(matches.get(0));
                    }
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etSymptoms = findViewById(R.id.et_symptoms);
        btnAnalyze = findViewById(R.id.btn_analyze);
        btnMenu = findViewById(R.id.btn_menu);
        btnVoice = findViewById(R.id.btn_voice);
        progressBar = findViewById(R.id.progress_bar);
        llWelcome = findViewById(R.id.ll_welcome);
        rvChat = findViewById(R.id.rv_chat);
        cvProfile = findViewById(R.id.cv_profile);

        setupRecyclerView();
        initializeSystemPrompt();

        OkHttpClient okHttpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build();

        apiService = retrofit.create(GroqApiService.class);

        // Initialize Text-To-Speech
        tts = new TextToSpeech(this, this);

        // Handle Window Insets for Gemini-like keyboard behavior
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            
            // Use the larger of system bar bottom (navigation) or IME (keyboard)
            int bottomPadding = Math.max(systemBars.bottom, ime.bottom);
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, bottomPadding);
            
            return WindowInsetsCompat.CONSUMED;
        });

        btnAnalyze.setOnClickListener(v -> analyzeSymptoms());
        btnVoice.setOnClickListener(v -> startVoiceInput());
        btnMenu.setOnClickListener(v -> resetTriage());
        cvProfile.setOnClickListener(v -> logout());
    }

    private void logout() {
        Intent intent = new Intent(MainActivity.this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

    private void setupRecyclerView() {
        chatAdapter = new ChatAdapter(chatMessages, this::speak);
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true); // Keeps messages at the bottom when keyboard appears
        rvChat.setLayoutManager(layoutManager);
        rvChat.setAdapter(chatAdapter);
    }

    private void initializeSystemPrompt() {
        conversationHistory.clear();
        String systemPrompt = "You are a concise medical triage assistant. Your goal is to evaluate symptom urgency.\n" +
                "1. Categorize urgency: LOW, MEDIUM, or HIGH.\n" +
                "2. Be extremely concise. Avoid long paragraphs. Use bullet points for advice.\n" +
                "3. If input is vague, ask 1-2 sharp follow-up questions. Do not ask too many at once.\n" +
                "4. NEVER diagnose or prescribe. Keep advice purely administrative.\n" +
                "5. Always include a 1-sentence medical disclaimer.\n" +
                "6. Respond ONLY in the user's language. Do not repeat previous advice if the conversation is ongoing.";
        conversationHistory.add(new GroqRequest.Message("system", systemPrompt));
    }

    private void resetTriage() {
        if (tts != null) tts.stop();
        initializeSystemPrompt();
        chatMessages.clear();
        chatAdapter.notifyDataSetChanged();
        llWelcome.setVisibility(View.VISIBLE);
        etSymptoms.setText("");
        Toast.makeText(this, "Triage session reset", Toast.LENGTH_SHORT).show();
    }

    private void startVoiceInput() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Describe your symptoms...");

        try {
            voiceLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Voice input not supported on this device", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (connectivityManager != null) {
            NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(connectivityManager.getActiveNetwork());
            return capabilities != null && (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
        }
        return false;
    }

    private void analyzeSymptoms() {
        String symptoms = etSymptoms.getText().toString().trim();
        if (symptoms.isEmpty()) {
            Toast.makeText(this, "Please describe your symptoms", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!isNetworkAvailable()) {
            Toast.makeText(this, "No internet connection. Please check your settings.", Toast.LENGTH_LONG).show();
            return;
        }

        // Hide welcome if it's the first message
        if (llWelcome.getVisibility() == View.VISIBLE) {
            llWelcome.setVisibility(View.GONE);
        }

        progressBar.setVisibility(View.VISIBLE);
        btnAnalyze.setEnabled(false);

        // Add user message to UI and history
        chatMessages.add(new ChatMessage(symptoms, ChatMessage.TYPE_USER));
        chatAdapter.notifyItemInserted(chatMessages.size() - 1);
        rvChat.smoothScrollToPosition(chatMessages.size() - 1);
        
        conversationHistory.add(new GroqRequest.Message("user", symptoms));
        etSymptoms.setText("");

        GroqRequest request = new GroqRequest(MODEL, conversationHistory);

        apiService.getChatCompletion(API_KEY, request).enqueue(new Callback<GroqResponse>() {
            @Override
            public void onResponse(Call<GroqResponse> call, Response<GroqResponse> response) {
                progressBar.setVisibility(View.GONE);
                btnAnalyze.setEnabled(true);

                if (response.isSuccessful() && response.body() != null && !response.body().choices.isEmpty()) {
                    String result = response.body().choices.get(0).message.content;
                    
                    // Add AI response to history and UI
                    conversationHistory.add(new GroqRequest.Message("assistant", result));
                    chatMessages.add(new ChatMessage(result, ChatMessage.TYPE_AI));
                    chatAdapter.notifyItemInserted(chatMessages.size() - 1);
                    rvChat.smoothScrollToPosition(chatMessages.size() - 1);
                } else {
                    String error = "Error: " + response.message();
                    chatMessages.add(new ChatMessage(error, ChatMessage.TYPE_AI));
                    chatAdapter.notifyItemInserted(chatMessages.size() - 1);
                }
            }

            @Override
            public void onFailure(Call<GroqResponse> call, Throwable t) {
                progressBar.setVisibility(View.GONE);
                btnAnalyze.setEnabled(true);
                String error = "Connection Error: " + t.getMessage();
                if (t instanceof java.net.UnknownHostException) {
                    error = "Unable to reach Aarogya servers. Please check your internet connection and DNS settings.";
                }
                chatMessages.add(new ChatMessage(error, ChatMessage.TYPE_AI));
                chatAdapter.notifyItemInserted(chatMessages.size() - 1);
                rvChat.smoothScrollToPosition(chatMessages.size() - 1);
            }
        });
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            int result = tts.setLanguage(Locale.getDefault());
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Toast.makeText(this, "Language not supported for TTS", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void speak(String text) {
        if (tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "AarogyaTTS");
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}