package com.financialcompass;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * Destination screen for the bottom navigation. It renders the page header for the selected
 * destination. The body stays an explicit "not connected" state until a repository exists,
 * rather than showing invented figures.
 */
public class PageFragment extends Fragment {

    private static final String ARG_TITLE = "title";
    private static final String ARG_SUBTITLE = "subtitle";

    public static PageFragment newInstance(String title, String subtitle) {
        PageFragment fragment = new PageFragment();
        Bundle args = new Bundle();
        args.putString(ARG_TITLE, title);
        args.putString(ARG_SUBTITLE, subtitle);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_page, container, false);

        Bundle args = getArguments();
        if (args != null) {
            TextView title = view.findViewById(R.id.page_title);
            TextView subtitle = view.findViewById(R.id.page_subtitle);
            title.setText(args.getString(ARG_TITLE, ""));
            subtitle.setText(args.getString(ARG_SUBTITLE, ""));
        }

        return view;
    }
}
