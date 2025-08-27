model path location
adb push "C:\Users\user\Downloads\gemma3_1b_it_int4.task" /sdcard/Android/data/com.example.ondevicemcp/files/llm

to do:
see when a calendar event is called, the model should have the knowledge of todays date, and using this and the prompt, it can estimate time and date of event (which is passed as params), then we write code in the calendartool to compare both of these with current date and time to find the exact epoch(millis) of the event we are trying to schedule. the code should handle the comparison and epoch millis calculation using these two values. note the app should explicitly get date and time context only when calendar events are executed.