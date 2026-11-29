package co.epitre.aelf_lectures.settings;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.preference.PreferenceFragmentCompat;
import androidx.recyclerview.widget.RecyclerView;

public abstract class BasePrefFragment extends PreferenceFragmentCompat implements SharedPreferences.OnSharedPreferenceChangeListener {
    @Override
    @NonNull
    public RecyclerView onCreateRecyclerView(@NonNull LayoutInflater inflater,  @NonNull ViewGroup parent, @Nullable Bundle savedInstanceState) {
        RecyclerView list = super.onCreateRecyclerView(inflater, parent, savedInstanceState);

        list.setClipToPadding(false);
        final int left = list.getPaddingLeft();
        final int top = list.getPaddingTop();
        final int right = list.getPaddingRight();
        final int bottom = list.getPaddingBottom();

        // Start preferences after the status bar, not under
        ViewCompat.setOnApplyWindowInsetsListener(list, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom);
            return windowInsets;
        });
        return list;
    }

    @Override
    public void onResume() {
        super.onResume();
        SharedPreferences settings = getPreferenceScreen().getSharedPreferences();
        if (settings != null) {
            settings.registerOnSharedPreferenceChangeListener(this);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        SharedPreferences settings = getPreferenceScreen().getSharedPreferences();
        if (settings != null) {
            settings.unregisterOnSharedPreferenceChangeListener(this);
        }
    }


    @Override
    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
        // Stop here is called with null preference pointer from the constructor
        if (sharedPreferences == null) {
            return;
        }

        // Apply changes so that sync engines takes them into account
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.apply(); // commit to file so that sync service is able to load it from disk
    }
}
