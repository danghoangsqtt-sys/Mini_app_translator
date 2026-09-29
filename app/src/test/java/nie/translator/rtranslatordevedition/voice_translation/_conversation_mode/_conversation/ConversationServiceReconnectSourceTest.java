/*
 * Copyright 2016 Luca Martino.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copyFile of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package nie.translator.rtranslatordevedition.voice_translation._conversation_mode._conversation;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ConversationServiceReconnectSourceTest {
    @Test
    public void serviceDestroysItsReconnectOwnerBeforeBluetoothTeardown() throws IOException {
        File serviceFile = new File("src/main/java/nie/translator/rtranslatordevedition/"
                + "voice_translation/_conversation_mode/_conversation/ConversationService.java");
        String source = new String(Files.readAllBytes(serviceFile.toPath()), Charset.forName("UTF-8"));

        int cleanup = source.indexOf("protected void cleanupAfterPromotion()");
        int lifecycleClosed = source.indexOf("closed = true;", cleanup);
        int lifecycleDestroyed = source.indexOf("scoReconnectCoordinator.destroy();", cleanup);
        int helperStopped = source.indexOf("mBluetoothHelper.stop();", cleanup);
        assertTrue("destroy lifecycle state must precede helper teardown",
                lifecycleClosed >= 0 && lifecycleClosed < lifecycleDestroyed
                        && lifecycleDestroyed < helperStopped);
        assertTrue(source.contains("scoReconnectCoordinator.scheduleReconnect(1000);"));
        assertTrue(source.contains("if (!isGenerationActive(generation))"));
        assertFalse(source.contains("static Handler mHandler"));
        assertTrue(source.contains("mainHandler.removeCallbacksAndMessages(null)"));
    }
}
