package com.minibank.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import java.util.random.RandomGenerator;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class AccountNumberGeneratorTest {

    private final AccountNumberGenerator generator = new AccountNumberGenerator();

    @RepeatedTest(5)
    void generatedNumbersHaveRightShapeAndPassLuhn() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            String number = generator.next();
            assertThat(number).hasSize(13).matches("[1-9]\\d{12}");
            assertThat(AccountNumberGenerator.isValid(number)).isTrue();
            seen.add(number);
        }
        assertThat(seen).hasSizeGreaterThan(995); // effectively no duplicates
    }

    @Test
    void checkDigitMatchesTheTextbookLuhnExample() {
        // 7992739871 + check digit 3 = 79927398713, the classic Luhn example.
        assertThat(AccountNumberGenerator.luhnCheckDigit("7992739871")).isEqualTo(3);
    }

    @Test
    void detectsASingleMistypedDigit() {
        String number = generator.next();
        char wrong = number.charAt(5) == '9' ? '0' : (char) (number.charAt(5) + 1);
        String typo = number.substring(0, 5) + wrong + number.substring(6);

        assertThat(AccountNumberGenerator.isValid(typo)).isFalse();
    }

    @Test
    void rejectsWrongLengthLettersAndLeadingZero() {
        assertThat(AccountNumberGenerator.isValid(null)).isFalse();
        assertThat(AccountNumberGenerator.isValid("123")).isFalse();
        assertThat(AccountNumberGenerator.isValid("12345678901a3")).isFalse();
        assertThat(AccountNumberGenerator.isValid("0123456789012")).isFalse();
    }

    @Test
    void neverStartsWithZeroEvenWhenRandomReturnsZero() {
        RandomGenerator alwaysZero = new RandomGenerator() {
            @Override
            public long nextLong() {
                return 0;
            }

            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };

        String number = new AccountNumberGenerator(alwaysZero).next();

        assertThat(number).startsWith("1");
        assertThat(AccountNumberGenerator.isValid(number)).isTrue();
    }
}
