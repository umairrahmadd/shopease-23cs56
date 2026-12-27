package pk.edu.nfciet.shopease;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.Locale;

public class PickupAdapter extends RecyclerView.Adapter<PickupAdapter.Holder> {
    public interface OnPoint {
        void on(PickupPoint p);
    }

    private final List<PickupPoint> points;
    private final OnPoint onPick, onDirections;

    public PickupAdapter(List<PickupPoint> points, OnPoint onPick, OnPoint onDirections) {
        this.points = points;
        this.onPick = onPick;
        this.onDirections = onDirections;
    }

    static class Holder extends RecyclerView.ViewHolder {
        TextView name, address, distance;
        Button directions;

        Holder(View v) {
            super(v);
            name = v.findViewById(R.id.tvName);
            address = v.findViewById(R.id.tvAddress);
            distance = v.findViewById(R.id.tvDistance);
            directions = v.findViewById(R.id.btnDirections);
        }
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_pickup, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        PickupPoint p = points.get(position);
        h.name.setText(p.name != null ? p.name : "");
        h.address.setText(p.address != null ? p.address : "");

        boolean known = p.distance >= 0;
        h.distance.setText(known ? String.format(Locale.US, "%.1f km", p.distance / 1000f) : "");
        h.distance.setVisibility(known ? View.VISIBLE : View.GONE);

        h.itemView.setBackgroundColor(known && position == 0 ? 0xFFFDF1DF : 0x00000000);
        h.itemView.setOnClickListener(v -> {
            if (onPick != null) onPick.on(p);
        });
        h.directions.setOnClickListener(v -> {
            if (onDirections != null) onDirections.on(p);
        });
    }

    @Override
    public int getItemCount() {
        return points.size();
    }
}
