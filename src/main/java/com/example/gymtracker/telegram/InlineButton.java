package com.example.gymtracker.telegram;

/**
 * One inline button of a Telegram inline keyboard.
 *
 * @param text         button label
 * @param callbackData opaque data sent back to the bot when the button is pressed
 */
public record InlineButton(String text, String callbackData) {
}