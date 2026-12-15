package rich.modules.impl.misc;

import org.junit.Test;
import static org.junit.Assert.*;

public class BalanceMessageTest {
    @Test public void acceptsOnlyBalance() {
        assertEquals(123456, BalanceMessage.parse("Ваш баланс: 123,456 $"));
        assertEquals(42, BalanceMessage.parse("[Банк] Ваш баланс: 42$"));
        for (String line : new String[]{"Steve: Ваш баланс: 50$", "Ваш баланс: -5$",
                "Ваш баланс: 1,23$", "Ваш баланс: 15$ текст", "Ваш баланс: 99999999999999999999999$"})
            assertEquals(0, BalanceMessage.parse(line));
    }
}
