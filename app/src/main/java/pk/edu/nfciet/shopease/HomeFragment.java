package pk.edu.nfciet.shopease;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.FirebaseFirestore;

import java.util.List;

public class HomeFragment extends Fragment {

    private ProductAdapter adapter;
    private ProgressBar progress;
    private TextView tvMessage;

    public HomeFragment() {
        super(R.layout.fragment_home);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        progress = view.findViewById(R.id.progress);
        tvMessage = view.findViewById(R.id.tvMessage);

        RecyclerView rv = view.findViewById(R.id.rvProducts);
        rv.setLayoutManager(new GridLayoutManager(requireContext(), 2));

        adapter = new ProductAdapter(p -> {
            Intent i = new Intent(requireContext(), ProductDetailActivity.class);
            i.putExtra("productId", p.id);
            startActivity(i);
        });
        rv.setAdapter(adapter);

        loadProducts();
    }

    private void loadProducts() {
        progress.setVisibility(View.VISIBLE);
        tvMessage.setVisibility(View.GONE);

        FirebaseFirestore.getInstance().collection("products").get()
                .addOnSuccessListener(snap -> {
                    if (!isAdded()) return;
                    progress.setVisibility(View.GONE);
                    List<Product> list = snap.toObjects(Product.class);
                    adapter.setItems(list);
                    if (list.isEmpty()) showMessage("No products yet.");
                })
                .addOnFailureListener(e -> {
                    if (!isAdded()) return;
                    progress.setVisibility(View.GONE);
                    showMessage("Could not load products. Tap to retry.");
                    tvMessage.setOnClickListener(v -> loadProducts());
                });
    }

    private void showMessage(String text) {
        tvMessage.setText(text);
        tvMessage.setVisibility(View.VISIBLE);
    }
}