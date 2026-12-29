/*
 * This file is part of ViaFabricPlus Bedrock - https://github.com/ViaVersionAddons/viafabricplus-bedrock
 * Copyright (C) 2021-2026 the original authors
 *                         - Florian Reuth <git@florianreuth.de>
 *                         - RK_01/RaphiMC
 * Copyright (C) 2023-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package net.pistonmaster.stackanvil.skins;

import java.awt.image.BufferedImage;
import java.util.Objects;
import java.util.function.DoubleSupplier;

/** Uploads frames for the separate animated surfaces in a Bedrock skin. */
public class SkinFrames {

    private static final int FRAMES_PER_SECOND = 7;

    private final BufferedImage image;
    protected final int width;
    protected final int height;
    protected final int frameCount;
    private final boolean vertical;
    private final boolean blinkingExpression;
    private final DoubleSupplier random;
    private BlinkState blinkState = BlinkState.DEFAULT;
    private float lastBlinkTime;
    private float returnFromBlink;
    private float lastSampleTime = Float.NaN;
    private boolean blinking;
    protected int currentFrame;

    public SkinFrames(final BufferedImage image, final int width, final int height, final float frames,
                      final boolean blinkingExpression, final DoubleSupplier random) {
        this.random = Objects.requireNonNull(random);
        this.image = image;
        this.width = width;
        this.height = height;
        this.blinkingExpression = blinkingExpression;
        final int declaredFrames = (int) frames;
        if (this.image == null
                || this.width <= 0
                || this.height <= 0
                || declaredFrames < 1
                || declaredFrames > 256
                || declaredFrames != frames
                || this.width > 1024
                || this.height > 1024
                || (long) this.image.getWidth() * this.image.getHeight() > 4 * 1024 * 1024) {
            throw new IllegalArgumentException("Invalid Bedrock skin animation");
        }
        if (declaredFrames == 1
                && this.image.getWidth() == this.width
                && this.image.getHeight() == this.height) {
            this.frameCount = 1;
            this.vertical = true;
        } else if (this.image.getWidth() == this.width
                && this.image.getHeight() == this.height * declaredFrames) {
            this.frameCount = declaredFrames;
            this.vertical = true;
        } else if (this.image.getWidth() == this.width * declaredFrames
                && this.image.getHeight() == this.height) {
            this.frameCount = declaredFrames;
            this.vertical = false;
        } else {
            throw new IllegalArgumentException(
                    "Animation frames do not match geometry texture size");
        }
    }

    public int frameIndex(final float lifeTimeSeconds) {
        if (!Float.isFinite(lifeTimeSeconds)) {
            throw new IllegalArgumentException("Invalid skin animation lifetime");
        }
        final float lifeTime = Math.max(0, lifeTimeSeconds);
        if (!this.blinkingExpression) {
            return (int) (Math.floor(lifeTime * FRAMES_PER_SECOND) % this.frameCount);
        }
        if (lifeTime < this.lastSampleTime) {
            this.blinkState = BlinkState.DEFAULT;
            this.blinking = false;
        }
        if (lifeTime != this.lastSampleTime) {
            // Bedrock 1.26.51.1's persona blink controller evaluates one state per frame.
            // Its random threshold is sampled on every open-state evaluation.
            switch (this.blinkState) {
                case DEFAULT -> {
                    this.blinking = false;
                    this.lastBlinkTime = lifeTime;
                    if (lifeTime != 0) this.blinkState = BlinkState.OPEN;
                }
                case OPEN -> {
                    this.blinking = false;
                    this.returnFromBlink = lifeTime + (float) (this.random.getAsDouble() * 0.2);
                    if (lifeTime
                            > this.lastBlinkTime + (float) (3 + this.random.getAsDouble() * 37)) {
                        this.blinkState = BlinkState.BLINK;
                    }
                }
                case BLINK -> {
                    this.blinking = true;
                    this.lastBlinkTime = lifeTime;
                    // This controller's blink state has no animations to await.
                    if (lifeTime > this.returnFromBlink) this.blinkState = BlinkState.OPEN;
                }
            }
            this.lastSampleTime = lifeTime;
        }
        return this.blinking ? this.frameCount / 2 : 0;
    }

    private enum BlinkState {
        DEFAULT,
        OPEN,
        BLINK
    }

    public BufferedImage frame(final int index) {
        if (index < 0 || index >= this.frameCount) {
            throw new IllegalArgumentException("Invalid animation frame index");
        }
        return this.image.getSubimage(
                this.vertical ? 0 : index * this.width,
                this.vertical ? index * this.height : 0,
                this.width,
                this.height);
    }

}
