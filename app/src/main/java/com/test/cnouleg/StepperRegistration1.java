package com.test.cnouleg;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModelProvider;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointBackward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
import com.test.cnouleg.api.LoginResult;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.SharedUtils;

import java.io.IOException;
import java.util.HashMap;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class StepperRegistration1 extends StepperFragment {

    private Context context;
    private RegistrationFormViewModel registrationFormViewModel;

    private TextInputLayout birthdateEditText;
    private EditText birthdateEditTextField;
    private TextInputLayout genderEditText;
    private MaterialAutoCompleteTextView genderEditTextField;

    private static final String[] GENDERS = {
            "male",
            "female",
            "other"
    };

    private String birthdate = null;
    private String gender = null;

    public StepperRegistration1() {}

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        context = requireContext();

        View view = inflater.inflate(R.layout.stepper_fragment_registration_1, container, false);
        registrationFormViewModel = new ViewModelProvider(requireActivity()).get(RegistrationFormViewModel.class);

        nextButton = view.findViewById(R.id.nextButton);
        progressIndicator = view.findViewById(R.id.formProgressBar);

        birthdateEditText = view.findViewById(R.id.birthdate_text_field);
        birthdateEditTextField = birthdateEditText.getEditText();
        assert birthdateEditTextField != null;

        View.OnClickListener openDatePicker = v -> {
            if (getParentFragmentManager().findFragmentByTag("birthday") != null) return;

            long today = MaterialDatePicker.todayInUtcMilliseconds();

            CalendarConstraints constraints = new CalendarConstraints.Builder()
                    .setValidator(DateValidatorPointBackward.before(today))
                    .setEnd(today)
                    .build();

            MaterialDatePicker<Long> datePicker = MaterialDatePicker.Builder.datePicker()
                    .setTitleText(R.string.form_birth_date)
                    .setCalendarConstraints(constraints)
                    .build();

            datePicker.addOnPositiveButtonClickListener(date -> {
                String formattedLocale = SharedUtils.FormatDateLocale(context, date);
                birthdateEditTextField.setText(formattedLocale);
                birthdate = SharedUtils.FormatDateApi(date);

                RegistrationFormViewModel.RegistrationFormState state = registrationFormViewModel.getUiState().getValue();
                if (state != null) {
                    state.birthdate = birthdate;
                }
            });

            datePicker.show(getParentFragmentManager(), "birthday");
        };

        birthdateEditTextField.setOnClickListener(openDatePicker);
        birthdateEditText.setEndIconOnClickListener(openDatePicker);

        birthdateEditTextField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                birthdateEditText.setError(null);
                birthdateEditText.setErrorEnabled(false);
            }
        });

        genderEditText = view.findViewById(R.id.gender_text_field);
        genderEditTextField = view.findViewById(R.id.genderEditText);

        String[] genderStrings = context.getResources().getStringArray(R.array.genders);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, R.layout.dropdown_item, genderStrings);
        genderEditTextField.setAdapter(adapter);

        genderEditTextField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                genderEditText.setError(null);
                genderEditText.setErrorEnabled(false);
            }
        });

        genderEditTextField.setOnItemClickListener((parent, view1, position, id) -> {
            gender = GENDERS[position];
            RegistrationFormViewModel.RegistrationFormState state = registrationFormViewModel.getUiState().getValue();
            if (state != null) {
                state.gender = gender;
            }
        });

        RegistrationFormViewModel.RegistrationFormState currentState = registrationFormViewModel.getUiState().getValue();
        if (currentState != null) {
            if (currentState.birthdate != null) {
                birthdate = currentState.birthdate;
            }
            if (currentState.gender != null) {
                gender = currentState.gender;
                for (int i = 0; i < GENDERS.length; i++) {
                    if (GENDERS[i].equals(gender)) {
                        genderEditTextField.setText(genderStrings[i], false);
                        break;
                    }
                }
            }
        }

        nextButton.setOnClickListener(v -> submitRegistration());

        return view;
    }

    private void submitRegistration() {
        final String fBirthdate = birthdate;
        final String fGender = gender;

        if (!Validate()) return;

        progressIndicator.setVisibility(View.VISIBLE);
        nextButton.setEnabled(false);

        RegistrationFormViewModel.RegistrationFormState state = registrationFormViewModel.getUiState().getValue();
        assert state != null;

        final String email = state.email;
        final String password = state.password;

        HashMap<String, String> requestBodyMap = new HashMap<>();
        requestBodyMap.put("email", email);
        requestBodyMap.put("password", password);
        requestBodyMap.put("username", state.username);
        requestBodyMap.put("birthdate", fBirthdate);
        requestBodyMap.put("gender", fGender);
        requestBodyMap.put("profile_pic_url", "");

        String json;
        try {
            json = StaticData.getMapper().writeValueAsString(requestBodyMap);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        RequestBody requestBody = RequestBody.create(json, MediaType.parse("application/json"));
        Request request = new Request.Builder()
                .url(SharedUtils.GetServer(context) + "/api/user/")
                .post(requestBody)
                .build();

        StaticData.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    progressIndicator.setVisibility(View.GONE);
                    nextButton.setEnabled(true);
                    Snackbar.make(nextButton, R.string.error_generic_server, Snackbar.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                boolean success = response.isSuccessful();
                if (response.body() != null) {
                    response.body().close();
                }

                if (!success) {
                    if (!isAdded()) return;
                    requireActivity().runOnUiThread(() -> {
                        progressIndicator.setVisibility(View.GONE);
                        nextButton.setEnabled(true);
                        Snackbar.make(nextButton, R.string.error_generic_server, Snackbar.LENGTH_SHORT).show();
                    });
                    return;
                }

                performAutoLogin(email, password, fBirthdate, fGender);
            }
        });
    }

    private void performAutoLogin(@NonNull String email, @NonNull String password,
                                  @NonNull String fBirthdate, @NonNull String fGender) {
        HashMap<String, String> loginBodyMap = new HashMap<>();
        loginBodyMap.put("email", email);
        loginBodyMap.put("password", password);

        String loginJson;
        try {
            loginJson = StaticData.getMapper().writeValueAsString(loginBodyMap);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        RequestBody loginBody = RequestBody.create(loginJson, MediaType.parse("application/json"));
        Request loginRequest = new Request.Builder()
                .url(SharedUtils.GetServer(context) + "/api/login/")
                .post(loginBody)
                .build();

        StaticData.getClient().newCall(loginRequest).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                advanceToFinalStep(fBirthdate, fGender);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                boolean loginSuccess = response.isSuccessful();
                String bodyString = response.body().string();
                response.body().close();

                if (loginSuccess && !bodyString.isEmpty()) {
                    LoginResult loginResult = StaticData.getMapper().readValue(bodyString, LoginResult.class);
                    if (loginResult.getToken() != null && !loginResult.getToken().isEmpty()) {
                        AccessTokenUtils.SaveToken(context.getApplicationContext(), loginResult.getToken());
                    }
                }

                advanceToFinalStep(fBirthdate, fGender);
            }
        });
    }

    private void advanceToFinalStep(@NonNull String fBirthdate, @NonNull String fGender) {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(() -> {
            progressIndicator.setVisibility(View.GONE);
            nextButton.setEnabled(true);
            registrationFormViewModel.UpdateSecondStep(fBirthdate, fGender);
        });
    }

    @Override
    protected boolean Validate() {
        boolean validate = true;

        if (birthdate == null || birthdate.trim().isEmpty()) {
            birthdateEditText.setErrorEnabled(true);
            birthdateEditText.setError(context.getString(R.string.error_birthdate_empty));
            validate = false;
        }
        if (gender == null || gender.trim().isEmpty()) {
            genderEditText.setErrorEnabled(true);
            genderEditText.setError(context.getString(R.string.error_gender_empty));
            validate = false;
        }

        return validate;
    }
}