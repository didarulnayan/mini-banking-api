package com.minibank.account;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

import org.springframework.stereotype.Component;

/**
 * Creates 13-digit account numbers: 1 non-zero digit + 11 random digits + 1 check digit.
 *
 * <p>Why random and not 1, 2, 3...? Sequential numbers let anyone guess other customers'
 * account numbers and how many customers the bank has. {@link SecureRandom} makes them
 * unpredictable.
 *
 * <p>Why a check digit? The last digit is calculated from the others with the Luhn
 * algorithm (the same one used on payment cards). If someone mistypes one digit, or
 * swaps two neighbouring digits, the number fails the check and can be rejected before
 * money is sent to the wrong account.
 */
@Component
public class AccountNumberGenerator {

    public static final int LENGTH = 13;

    private final RandomGenerator random;

    public AccountNumberGenerator() {
        this(new SecureRandom());
    }

    /** Lets tests pass a predictable random generator. */
    AccountNumberGenerator(RandomGenerator random) {
        this.random = random;
    }

    public String next() {
        StringBuilder number = new StringBuilder(LENGTH);
        number.append(1 + random.nextInt(9));              // first digit 1-9: no leading zero
        for (int i = 1; i < LENGTH - 1; i++) {
            number.append(random.nextInt(10));
        }
        number.append(luhnCheckDigit(number));
        return number.toString();
    }

    /** True if the value has the right length, only digits and a correct check digit. */
    public static boolean isValid(String accountNumber) {
        if (accountNumber == null || !accountNumber.matches("[1-9]\\d{" + (LENGTH - 1) + "}")) {
            return false;
        }
        return luhnSum(accountNumber, false) % 10 == 0;
    }

    /** The digit that, appended to {@code payload}, makes a valid Luhn number. */
    static int luhnCheckDigit(CharSequence payload) {
        return (10 - luhnSum(payload, true) % 10) % 10;
    }

    /**
     * Luhn: walking from the right, double every second digit (if the result is above 9,
     * subtract 9) and add everything up. {@code doubleRightmost} is true while computing a
     * check digit, because the digit that will be appended is not in {@code digits} yet.
     */
    private static int luhnSum(CharSequence digits, boolean doubleRightmost) {
        int sum = 0;
        boolean doubleIt = doubleRightmost;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int digit = digits.charAt(i) - '0';
            if (doubleIt) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleIt = !doubleIt;
        }
        return sum;
    }
}
