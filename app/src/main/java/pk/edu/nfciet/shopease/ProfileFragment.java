package pk.edu.nfciet.shopease;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

public class ProfileFragment extends Fragment {

    private EditText etName, etPhone, etCity, etAddress;
    private Button btnSave;
    private ProgressBar progress;
    private DocumentReference userRef;

    public ProfileFragment() {
        super(R.layout.fragment_profile);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        etName = view.findViewById(R.id.etName);
        etPhone = view.findViewById(R.id.etPhone);
        etCity = view.findViewById(R.id.etCity);
        etAddress = view.findViewById(R.id.etAddress);
        btnSave = view.findViewById(R.id.btnSave);
        progress = view.findViewById(R.id.progress);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        ((TextView) view.findViewById(R.id.tvEmail)).setText(user.getEmail());
        userRef = FirebaseFirestore.getInstance().collection("users").document(user.getUid());

        userRef.get().addOnSuccessListener(doc -> {
            if (!isAdded()) return;
            etName.setText(doc.getString("name"));
            etPhone.setText(doc.getString("phone"));
            etCity.setText(doc.getString("city"));
            etAddress.setText(doc.getString("address"));
        });

        btnSave.setOnClickListener(v -> saveProfile());
    }

    private void saveProfile() {
        String name = etName.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();
        String city = etCity.getText().toString().trim();
        String address = etAddress.getText().toString().trim();

        if (name.isEmpty()) {
            etName.setError("Enter your name");
            return;
        }
        if (!phone.matches("03\\d{9}")) {
            etPhone.setError("11 digits starting with 03");
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("name", name);
        data.put("phone", phone);
        data.put("city", city);
        data.put("address", address);

        btnSave.setEnabled(false);
        progress.setVisibility(View.VISIBLE);

        userRef.set(data, SetOptions.merge()).addOnCompleteListener(task -> {
            if (!isAdded()) return;
            btnSave.setEnabled(true);
            progress.setVisibility(View.GONE);
            Toast.makeText(
                    requireContext(),
                    task.isSuccessful() ? "Profile saved" : "Could not save, try again",
                    Toast.LENGTH_SHORT
            ).show();
        });
    }
}