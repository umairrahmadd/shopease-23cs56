package pk.edu.nfciet.shopease;

import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.ArrayList;
import java.util.List;

public class PickupActivity extends AppCompatActivity {
    private final List<PickupPoint> points = new ArrayList<>();
    private PickupAdapter adapter;
    private TextView tvStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pickup);
        setSupportActionBar(findViewById(R.id.toolbar));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        tvStatus = findViewById(R.id.tvStatus);
        RecyclerView rv = findViewById(R.id.rvPoints);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new PickupAdapter(points, this::pick, this::openInMaps);
        rv.setAdapter(adapter);
        loadPoints();
    }

    private void loadPoints() {
        FirebaseFirestore.getInstance().collection("pickupPoints").get()
                .addOnSuccessListener(snap -> {
                    points.clear();
                    points.addAll(snap.toObjects(PickupPoint.class));
                    adapter.notifyDataSetChanged();
                    tvStatus.setText(points.size() + " pickup points");
                })
                .addOnFailureListener(e -> tvStatus.setText("Could not load pickup points."));
    }

    private void pick(PickupPoint p) {
        // Step 5 fills this in
        Toast.makeText(this, p.name, Toast.LENGTH_SHORT).show();
    }

    private void openInMaps(PickupPoint p) {
        // Step 4 fills this in
        Toast.makeText(this, "Directions come in Step 4", Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
