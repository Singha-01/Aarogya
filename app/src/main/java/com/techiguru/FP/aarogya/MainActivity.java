package com.techiguru.FP.aarogya;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.location.Location;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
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

public class MainActivity extends AppCompatActivity implements TextToSpeech.OnInitListener, ChatAdapter.OnChatActionListener {
    private static final String BASE_URL = "https://api.groq.com/";
    private static final String API_KEY = BuildConfig.GROQ_API_KEY;
    private static final String TEXT_MODEL = "llama-3.3-70b-versatile";
    private static final String VISION_MODEL = "llama-3.2-11b-vision-instant";

    private EditText etSymptoms;
    private ImageButton btnAnalyze;
    private ImageButton btnVoice, btnMenu, btnAddFile;
    private ProgressBar progressBar;
    private LinearLayout llWelcome;
    private RecyclerView rvChat;
    private ChatAdapter chatAdapter;
    private List<ChatMessage> chatMessages = new ArrayList<>();
    private List<GroqRequest.Message> conversationHistory = new ArrayList<>();
    private GroqApiService apiService;
    private View cvProfile;
    private TextToSpeech tts;
    private Uri cameraImageUri;
    private DatabaseReference mDatabase;
    private String userId;
    private String currentSessionId;
    private DrawerLayout drawerLayout;

    private FrameLayout flAttachmentPreview;
    private ImageView ivPreview;
    private ImageButton btnRemoveAttachment;
    private String stagedDataUrl = null;
    private String stagedExtractedText = null;

    private final ActivityResultLauncher<String> filePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) {
                    processFile(uri);
                }
            }
    );

    private final ActivityResultLauncher<Uri> cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.TakePicture(),
            success -> {
                if (success && cameraImageUri != null) {
                    processFile(cameraImageUri);
                }
            }
    );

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
        btnAddFile = findViewById(R.id.btn_add_file);
        progressBar = findViewById(R.id.progress_bar);
        llWelcome = findViewById(R.id.ll_welcome);
        rvChat = findViewById(R.id.rv_chat);
        cvProfile = findViewById(R.id.cv_profile);
        flAttachmentPreview = findViewById(R.id.fl_attachment_preview);
        ivPreview = findViewById(R.id.iv_preview);
        btnRemoveAttachment = findViewById(R.id.btn_remove_attachment);
        drawerLayout = findViewById(R.id.drawer_layout);

        FirebaseAuth mAuth = FirebaseAuth.getInstance();
        if (mAuth.getCurrentUser() != null) {
            userId = mAuth.getCurrentUser().getUid();
            currentSessionId = String.valueOf(System.currentTimeMillis());
            mDatabase = FirebaseDatabase.getInstance("https://aarogya-c41fc-default-rtdb.firebaseio.com/").getReference().child("users").child(userId);
        }

        setupRecyclerView();
        initializeSystemPrompt();
        loadActiveSession();
        loadHistoryList();
        PDFBoxResourceLoader.init(getApplicationContext());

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
        btnAddFile.setOnClickListener(v -> showAttachmentMenu());
        btnRemoveAttachment.setOnClickListener(v -> removeAttachment());
        btnMenu.setOnClickListener(v -> drawerLayout.openDrawer(androidx.core.view.GravityCompat.START));
        findViewById(R.id.btn_new_chat).setOnClickListener(v -> {
            resetTriage();
            drawerLayout.closeDrawers();
        });
        cvProfile.setOnClickListener(v -> logout());
    }

    private void removeAttachment() {
        stagedDataUrl = null;
        stagedExtractedText = null;
        flAttachmentPreview.setVisibility(View.GONE);
        ivPreview.setImageDrawable(null);
    }

    private void showAttachmentMenu() {
        BottomSheetDialog bottomSheetDialog = new BottomSheetDialog(this);
        View view = getLayoutInflater().inflate(R.layout.layout_attachment_bottom_sheet, null);
        bottomSheetDialog.setContentView(view);

        view.findViewById(R.id.option_camera).setOnClickListener(v -> {
            bottomSheetDialog.dismiss();
            checkCameraPermissionAndLaunch();
        });

        view.findViewById(R.id.option_gallery).setOnClickListener(v -> {
            bottomSheetDialog.dismiss();
            filePickerLauncher.launch("image/*");
        });

        view.findViewById(R.id.option_file).setOnClickListener(v -> {
            bottomSheetDialog.dismiss();
            filePickerLauncher.launch("*/*");
        });

        bottomSheetDialog.show();
    }

    private void checkCameraPermissionAndLaunch() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 102);
        } else {
            launchCamera();
        }
    }

    private void launchCamera() {
        java.io.File photoFile = new java.io.File(getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "temp_image_" + System.currentTimeMillis() + ".jpg");
        cameraImageUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", photoFile);
        cameraLauncher.launch(cameraImageUri);
    }

    private void processFile(Uri uri) {
        String mimeType = getContentResolver().getType(uri);
        
        // Handle cases where mimeType might be null
        if (mimeType == null) {
            String extension = android.webkit.MimeTypeMap.getFileExtensionFromUrl(uri.toString());
            if (extension != null) {
                mimeType = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.toLowerCase());
            }
        }
        
        if (mimeType == null && uri.toString().endsWith(".jpg")) {
            mimeType = "image/jpeg";
        }

        flAttachmentPreview.setVisibility(View.VISIBLE);

        if (mimeType != null && mimeType.contains("pdf")) {
            ivPreview.setImageResource(android.R.drawable.ic_menu_save); // Placeholder for PDF
            extractTextFromPdfToStage(uri);
        } else if (mimeType != null && mimeType.contains("image")) {
            ivPreview.setImageURI(uri);
            prepareImageToStage(uri);
        } else {
            removeAttachment();
            Toast.makeText(this, "Unsupported file type", Toast.LENGTH_SHORT).show();
        }
    }

    private void prepareImageToStage(Uri uri) {
        new Thread(() -> {
            try {
                InputStream inputStream = getContentResolver().openInputStream(uri);
                Bitmap originalBitmap = BitmapFactory.decodeStream(inputStream);
                
                int maxWidth = 1024;
                int maxHeight = 1024;
                float scale = Math.min((float) maxWidth / originalBitmap.getWidth(), (float) maxHeight / originalBitmap.getHeight());
                Bitmap bitmap = originalBitmap;
                if (scale < 1.0) {
                    bitmap = Bitmap.createScaledBitmap(originalBitmap, (int) (originalBitmap.getWidth() * scale), (int) (originalBitmap.getHeight() * scale), true);
                }

                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.JPEG, 70, byteArrayOutputStream);
                byte[] byteArray = byteArrayOutputStream.toByteArray();
                String base64Image = Base64.encodeToString(byteArray, Base64.NO_WRAP);
                stagedDataUrl = "data:image/jpeg;base64," + base64Image;
            } catch (Exception e) {
                runOnUiThread(() -> {
                    removeAttachment();
                    Toast.makeText(MainActivity.this, "Error processing image", Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    private void extractTextFromPdfToStage(Uri uri) {
        progressBar.setVisibility(View.VISIBLE);
        new Thread(() -> {
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                PDDocument document = PDDocument.load(is);
                PDFTextStripper stripper = new PDFTextStripper();
                stagedExtractedText = stripper.getText(document);
                document.close();
                runOnUiThread(() -> progressBar.setVisibility(View.GONE));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    removeAttachment();
                    Toast.makeText(MainActivity.this, "Error reading PDF", Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    private void analyzeSymptoms() {
        String symptoms = etSymptoms.getText().toString().trim();
        
        if (symptoms.isEmpty() && stagedDataUrl == null && stagedExtractedText == null) {
            Toast.makeText(this, "Please describe your symptoms or provide a prompt", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!isNetworkAvailable()) {
            Toast.makeText(this, "No internet connection", Toast.LENGTH_LONG).show();
            return;
        }

        if (llWelcome.getVisibility() == View.VISIBLE) {
            llWelcome.setVisibility(View.GONE);
        }

        progressBar.setVisibility(View.VISIBLE);
        btnAnalyze.setEnabled(false);

        String displayMessage = symptoms;
        if (displayMessage.isEmpty()) {
            displayMessage = (stagedDataUrl != null) ? "Sent an image" : "Sent a document";
        }

        chatMessages.add(new ChatMessage(displayMessage, ChatMessage.TYPE_USER));
        saveMessageToFirebase(chatMessages.get(chatMessages.size() - 1));
        chatAdapter.notifyItemInserted(chatMessages.size() - 1);
        rvChat.smoothScrollToPosition(chatMessages.size() - 1);
        
        if (stagedDataUrl != null) {
            String prompt = symptoms.isEmpty() ? "Analyze this medical image." : symptoms;
            sendMultimodalRequestToAi(prompt, stagedDataUrl);
            stagedDataUrl = null; // Clear staging
        } else if (stagedExtractedText != null) {
            String prompt = symptoms + "\n\nAttached Document Content:\n" + stagedExtractedText;
            analyzeSymptomsWithText(prompt);
            stagedExtractedText = null; // Clear staging
        } else {
            conversationHistory.add(new GroqRequest.Message("user", symptoms));
            sendTextRequestToAi();
        }

        etSymptoms.setText("");
        flAttachmentPreview.setVisibility(View.GONE);
    }

    private void sendTextRequestToAi() {
        GroqRequest request = new GroqRequest(TEXT_MODEL, conversationHistory);
        apiService.getChatCompletion(API_KEY, request).enqueue(new Callback<GroqResponse>() {
            @Override
            public void onResponse(Call<GroqResponse> call, Response<GroqResponse> response) {
                progressBar.setVisibility(View.GONE);
                btnAnalyze.setEnabled(true);
                if (response.isSuccessful() && response.body() != null && !response.body().choices.isEmpty()) {
                    String result = response.body().choices.get(0).message.content;
                    conversationHistory.add(new GroqRequest.Message("assistant", result));
                    ChatMessage aiMsg = new ChatMessage(result, ChatMessage.TYPE_AI);
                    chatMessages.add(aiMsg);
                    saveMessageToFirebase(aiMsg);
                    chatAdapter.notifyItemInserted(chatMessages.size() - 1);
                    rvChat.smoothScrollToPosition(chatMessages.size() - 1);
                }
            }

            @Override
            public void onFailure(Call<GroqResponse> call, Throwable t) {
                progressBar.setVisibility(View.GONE);
                btnAnalyze.setEnabled(true);
                Toast.makeText(MainActivity.this, "Failed to get response", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void logout() {
        FirebaseAuth.getInstance().signOut();
        Intent intent = new Intent(MainActivity.this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

    private void loadActiveSession() {
        if (mDatabase == null) return;
        
        mDatabase.child("active_session_id").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    currentSessionId = snapshot.getValue(String.class);
                } else {
                    currentSessionId = String.valueOf(System.currentTimeMillis());
                    mDatabase.child("active_session_id").setValue(currentSessionId);
                }
                loadChatMessages(currentSessionId);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void loadChatMessages(String sessionId) {
        mDatabase.child("sessions").child(sessionId).child("messages").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                chatMessages.clear();
                conversationHistory.clear();
                initializeSystemPrompt();
                
                for (DataSnapshot data : snapshot.getChildren()) {
                    ChatMessage msg = data.getValue(ChatMessage.class);
                    if (msg != null) {
                        chatMessages.add(msg);
                        String role = (msg.getType() == ChatMessage.TYPE_USER) ? "user" : "assistant";
                        conversationHistory.add(new GroqRequest.Message(role, msg.getContent()));
                    }
                }
                chatAdapter.notifyDataSetChanged();
                if (!chatMessages.isEmpty()) {
                    rvChat.smoothScrollToPosition(chatMessages.size() - 1);
                    llWelcome.setVisibility(View.GONE);
                } else {
                    llWelcome.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void loadHistoryList() {
        RecyclerView rvHistory = findViewById(R.id.rv_history);
        List<SessionItem> sessions = new ArrayList<>();
        HistoryAdapter historyAdapter = new HistoryAdapter(sessions, sessionId -> {
            currentSessionId = sessionId;
            mDatabase.child("active_session_id").setValue(sessionId);
            removeAttachment();
            loadChatMessages(sessionId);
            drawerLayout.closeDrawers();
        });
        rvHistory.setLayoutManager(new LinearLayoutManager(this));
        rvHistory.setAdapter(historyAdapter);

        mDatabase.child("sessions").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                sessions.clear();
                for (DataSnapshot data : snapshot.getChildren()) {
                    String id = data.getKey();
                    String title = data.child("title").getValue(String.class);
                    if (title == null) title = "New Chat";
                    sessions.add(new SessionItem(id, title));
                }
                java.util.Collections.reverse(sessions);
                historyAdapter.notifyDataSetChanged();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void saveMessageToFirebase(ChatMessage message) {
        if (mDatabase != null && currentSessionId != null) {
            DatabaseReference sessionRef = mDatabase.child("sessions").child(currentSessionId);
            sessionRef.child("messages").push().setValue(message);
            
            if (message.getType() == ChatMessage.TYPE_USER) {
                sessionRef.child("title").addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists()) {
                            String title = message.getContent();
                            if (title.length() > 30) title = title.substring(0, 27) + "...";
                            sessionRef.child("title").setValue(title);
                        }
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
            }
        }
    }

    private void setupRecyclerView() {
        chatAdapter = new ChatAdapter(chatMessages, this);
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true); // Keeps messages at the bottom when keyboard appears
        rvChat.setLayoutManager(layoutManager);
        rvChat.setAdapter(chatAdapter);
    }

    private void initializeSystemPrompt() {
        conversationHistory.clear();
        String systemPrompt = "You are a concise medical triage assistant. Your goal is to evaluate symptom urgency.\n" +
                "1. Categorize urgency: LOW, MEDIUM, or HIGH.\n" +
                "2. If urgency is HIGH, you MUST start your response with the phrase 'URGENCY: HIGH'.\n" +
                "3. Be extremely concise. Avoid long paragraphs. Use bullet points for advice.\n" +
                "4. If input is vague, ask 1-2 sharp follow-up questions. Do not ask too many at once.\n" +
                "5. NEVER diagnose or prescribe. Keep advice purely administrative.\n" +
                "6. Always include a 1-sentence medical disclaimer.\n" +
                "7. Respond ONLY in the user's language. Do not repeat previous advice if the conversation is ongoing.";
        conversationHistory.add(new GroqRequest.Message("system", systemPrompt));
    }

    private void resetTriage() {
        if (tts != null) tts.stop();
        currentSessionId = String.valueOf(System.currentTimeMillis());
        if (mDatabase != null) mDatabase.child("active_session_id").setValue(currentSessionId);
        
        initializeSystemPrompt();
        chatMessages.clear();
        chatAdapter.notifyDataSetChanged();
        llWelcome.setVisibility(View.VISIBLE);
        etSymptoms.setText("");
        removeAttachment();
        Toast.makeText(this, "New chat started", Toast.LENGTH_SHORT).show();
    }

    // Helper classes for history
    static class SessionItem {
        String id, title;
        SessionItem(String id, String title) { this.id = id; this.title = title; }
    }

    static class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.ViewHolder> {
        List<SessionItem> items;
        java.util.function.Consumer<String> listener;
        HistoryAdapter(List<SessionItem> items, java.util.function.Consumer<String> listener) {
            this.items = items;
            this.listener = listener;
        }
        @NonNull @Override public ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int vt) {
            View v = android.view.LayoutInflater.from(p.getContext()).inflate(R.layout.item_history_session, p, false);
            return new ViewHolder(v);
        }
        @Override public void onBindViewHolder(@NonNull ViewHolder h, int pos) {
            SessionItem item = items.get(pos);
            h.tvTitle.setText(item.title);
            h.itemView.setOnClickListener(v -> listener.accept(item.id));
        }
        @Override public int getItemCount() { return items.size(); }
        static class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvTitle;
            ViewHolder(View v) { 
                super(v);
                tvTitle = v.findViewById(R.id.tv_session_title);
            }
        }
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

    private void sendMultimodalRequestToAi(String prompt, String dataUrl) {
        if (!isNetworkAvailable()) {
            progressBar.setVisibility(View.GONE);
            btnAnalyze.setEnabled(true);
            return;
        }

        List<GroqRequest.ContentItem> contentItems = new ArrayList<>();
        contentItems.add(new GroqRequest.ContentItem(prompt));
        contentItems.add(new GroqRequest.ContentItem(dataUrl, "low"));

        List<GroqRequest.Message> visionHistory = new ArrayList<>();
        visionHistory.add(new GroqRequest.Message("user", contentItems));

        GroqRequest request = new GroqRequest(VISION_MODEL, visionHistory);

        apiService.getChatCompletion(API_KEY, request).enqueue(new Callback<GroqResponse>() {
            @Override
            public void onResponse(Call<GroqResponse> call, Response<GroqResponse> response) {
                progressBar.setVisibility(View.GONE);
                btnAnalyze.setEnabled(true);
                if (response.isSuccessful() && response.body() != null && !response.body().choices.isEmpty()) {
                    String result = response.body().choices.get(0).message.content;
                    conversationHistory.add(new GroqRequest.Message("assistant", result));
                    ChatMessage aiMsg = new ChatMessage(result, ChatMessage.TYPE_AI);
                    chatMessages.add(aiMsg);
                    saveMessageToFirebase(aiMsg);
                    chatAdapter.notifyItemInserted(chatMessages.size() - 1);
                    rvChat.smoothScrollToPosition(chatMessages.size() - 1);
                } else {
                    Toast.makeText(MainActivity.this, "AI Vision failed", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<GroqResponse> call, Throwable t) {
                progressBar.setVisibility(View.GONE);
                btnAnalyze.setEnabled(true);
                Toast.makeText(MainActivity.this, "Connection error", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void analyzeSymptomsWithText(String prompt) {
        if (!isNetworkAvailable()) {
            progressBar.setVisibility(View.GONE);
            btnAnalyze.setEnabled(true);
            return;
        }

        conversationHistory.add(new GroqRequest.Message("user", prompt));
        sendTextRequestToAi();
    }

    private String getFileName(Uri uri) {
        String result = null;
        if (uri.getScheme().equals("content")) {
            try (android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (index != -1) result = cursor.getString(index);
                }
            }
        }
        if (result == null) {
            result = uri.getPath();
            int cut = result.lastIndexOf('/');
            if (cut != -1) result = result.substring(cut + 1);
        }
        return result;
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

    @Override
    public void onSpeak(String text) {
        if (tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "AarogyaTTS");
        }
    }

    @Override
    public void onCallAmbulance() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            
            ActivityCompat.requestPermissions(this, 
                new String[]{Manifest.permission.CALL_PHONE, Manifest.permission.ACCESS_FINE_LOCATION}, 101);
            return;
        }

        String locationInfo = "Location unknown";
        LocationManager locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (locationManager != null) {
            Location location = null;
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                location = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                if (location == null) {
                    location = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                }
            }
            
            if (location != null) {
                locationInfo = "Lat: " + location.getLatitude() + ", Lon: " + location.getLongitude();
            }
        }

        Toast.makeText(this, "Emergency! Sharing location: " + locationInfo, Toast.LENGTH_LONG).show();
        
        Intent intent = new Intent(Intent.ACTION_DIAL); // Use ACTION_DIAL for safety in testing, or ACTION_CALL for direct
        intent.setData(Uri.parse("tel:102")); 
        startActivity(intent);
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