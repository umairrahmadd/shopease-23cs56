package pk.edu.nfciet.shopease;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.GeoPoint;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CheckoutActivity extends AppCompatActivity {

    private EditText etName, etPhone, etCity, etAddress;
    private TextView tvItemsCount, tvSubtotal, tvDelivery, tvTotal, tvPickup;
    private Button btnPlace;
    private RadioGroup rgDelivery;
    private View addressBox, pickupBox;

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private List<DocumentSnapshot> cartDocs = new ArrayList<>();
    private long subtotal, delivery, cartItemCount;
    private PickupPoint chosen;

    private final ActivityResultLauncher<Intent> pickLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                Intent d = result.getData();
                chosen = new PickupPoint();
                chosen.id = d.getStringExtra("id");
                chosen.name = d.getStringExtra("name");
                chosen.address = d.getStringExtra("address");
                chosen.lat = d.getDoubleExtra("lat", 0);
                chosen.lng = d.getDoubleExtra("lng", 0);
                if (tvPickup != null) {
                    tvPickup.setText(getString(R.string.pickup_selected_fmt, chosen.name, chosen.address));
                }
                updateSummary();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkout);

        View root = findViewById(R.id.rootCheckout);
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }

        setSupportActionBar(findViewById(R.id.toolbar));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        etName = findViewById(R.id.etName);
        etPhone = findViewById(R.id.etPhone);
        etCity = findViewById(R.id.etCity);
        etAddress = findViewById(R.id.etAddress);
        tvItemsCount = findViewById(R.id.tvItemsCount);
        tvSubtotal = findViewById(R.id.tvSubtotal);
        tvDelivery = findViewById(R.id.tvDelivery);
        tvTotal = findViewById(R.id.tvTotal);
        tvPickup = findViewById(R.id.tvPickup);
        btnPlace = findViewById(R.id.btnPlaceOrder);
        rgDelivery = findViewById(R.id.rgDelivery);
        addressBox = findViewById(R.id.addressBox);
        pickupBox = findViewById(R.id.pickupBox);

        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            finish();
            return;
        }

        CollectionReference cartRef = db.collection("carts").document(uid).collection("items");
        cartRef.get().addOnSuccessListener(snap -> {
            cartDocs = snap.getDocuments();
            long itemCount = 0;
            subtotal = 0;
            for (DocumentSnapshot d : cartDocs) {
                Long price = d.getLong("price");
                Long qty = d.getLong("quantity");
                if (price != null && qty != null) {
                    itemCount += qty;
                    subtotal += price * qty;
                }
            }
            cartItemCount = itemCount;
            delivery = (subtotal == 0 || subtotal >= 5000) ? 0 : 200;
            updateSummary();
        });

        rgDelivery.setOnCheckedChangeListener((group, id) -> {
            boolean pickup = id == R.id.rbPickup;
            addressBox.setVisibility(pickup ? View.GONE : View.VISIBLE);
            pickupBox.setVisibility(pickup ? View.VISIBLE : View.GONE);
            updateSummary();
        });

        findViewById(R.id.btnChoosePickup).setOnClickListener(v ->
                pickLauncher.launch(new Intent(this, PickupActivity.class)));

        btnPlace.setOnClickListener(v -> placeOrder());
    }

    private boolean isPickup() {
        return rgDelivery != null && rgDelivery.getCheckedRadioButtonId() == R.id.rbPickup;
    }

    private void updateSummary() {
        long fee = isPickup() ? 0 : delivery;
        long total = subtotal + fee;

        tvItemsCount.setText(getString(R.string.summary_items_fmt, cartItemCount));
        tvSubtotal.setText(getString(R.string.summary_subtotal_fmt, subtotal));
        if (fee == 0) {
            tvDelivery.setText(R.string.summary_delivery_free);
        } else {
            tvDelivery.setText(getString(R.string.summary_delivery_fmt, fee));
        }
        tvTotal.setText(getString(R.string.summary_total_fmt, total));
    }

    private void placeOrder() {
        boolean pickup = isPickup();
        String name = etName.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();
        String city = etCity.getText().toString().trim();
        String address = etAddress.getText().toString().trim();

        if (name.isEmpty()) {
            etName.setError(getString(R.string.err_full_name_required));
            return;
        }
        if (!phone.matches("03\\d{9}")) {
            etPhone.setError(getString(R.string.err_phone_required));
            return;
        }
        if (!pickup && city.isEmpty()) {
            etCity.setError(getString(R.string.err_city_required));
            return;
        }
        if (!pickup && address.isEmpty()) {
            etAddress.setError(getString(R.string.err_address_required));
            return;
        }
        if (pickup && chosen == null) {
            Toast.makeText(this, "Choose a pickup point", Toast.LENGTH_SHORT).show();
            return;
        }
        if (cartDocs.isEmpty()) {
            Toast.makeText(this, R.string.cart_empty, Toast.LENGTH_SHORT).show();
            return;
        }

        List<Map<String, Object>> orderItems = new ArrayList<>();
        for (DocumentSnapshot d : cartDocs) {
            Map<String, Object> row = new HashMap<>();
            row.put("productId", d.getId());
            row.put("title", d.getString("title"));
            row.put("price", d.getLong("price"));
            row.put("quantity", d.getLong("quantity"));
            orderItems.add(row);
        }

        long fee = pickup ? 0 : delivery;

        Map<String, Object> order = new HashMap<>();
        order.put("userId", FirebaseAuth.getInstance().getUid());
        order.put("items", orderItems);
        order.put("subtotal", subtotal);
        order.put("deliveryFee", fee);
        order.put("total", subtotal + fee);
        order.put("deliveryType", pickup ? "pickup" : "home");

        if (pickup) {
            Map<String, Object> pp = new HashMap<>();
            pp.put("id", chosen.id);
            pp.put("name", chosen.name);
            pp.put("address", chosen.address);
            pp.put("location", new GeoPoint(chosen.lat, chosen.lng));
            pp.put("customerName", name);
            pp.put("customerPhone", phone);
            order.put("pickupPoint", pp);
        } else {
            Map<String, Object> deliveryAddress = new HashMap<>();
            deliveryAddress.put("name", name);
            deliveryAddress.put("phone", phone);
            deliveryAddress.put("city", city);
            deliveryAddress.put("street", address);
            order.put("address", deliveryAddress);
        }

        order.put("paymentMethod", "COD");
        order.put("status", "placed");
        order.put("createdAt", FieldValue.serverTimestamp());

        btnPlace.setEnabled(false);

        WriteBatch batch = db.batch();
        DocumentReference orderRef = db.collection("orders").document();
        batch.set(orderRef, order);
        for (DocumentSnapshot d : cartDocs) {
            batch.delete(d.getReference());
        }

        batch.commit()
                .addOnSuccessListener(v -> {
                    OrderNotifier.show(getApplicationContext(), orderRef.getId());
                    Toast.makeText(this, getString(R.string.order_placed_fmt, orderRef.getId()), Toast.LENGTH_LONG).show();
                    Intent i = new Intent(this, ProductListActivity.class);
                    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                })
                .addOnFailureListener(e -> {
                    btnPlace.setEnabled(true);
                    Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
