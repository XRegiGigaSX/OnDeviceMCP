package com.example.ondevicemcp.tools

import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import com.example.ondevicemcp.agent.AgentTool
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.util.TimeZone
import javax.inject.Inject

// An agentic tool that interacts with the Android Calendar Provider.
// The class is provided by Hilt, hence using @Inject
//==========
//@ApplicationContext private val context: Context: This tells Hilt to
// automatically provide the application's global Context.
// The Context is a crucial Android object that gives our tool access
// to the OS, including the Calendar service
class CalendarTool @Inject constructor(
    @ApplicationContext private val context: Context
) : AgentTool {
    override val name = "create_calendar_event"
    override val description = "Creates a calendar event. Parameters: title (string), startTime (long, epoch milliseconds)."

    override suspend fun execute(params: JSONObject) : String {
        return try{
            val title = params.getString("title")
            val startTime = params.getLong("startTime")
            val values = ContentValues().apply {
                put(CalendarContract.Events.DTSTART, startTime)
                put(CalendarContract.Events.DTEND, startTime + 3600 * 1000) // Default to 1 hour event
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DESCRIPTION, "Event created by OndeviceMCP Agent")
                put(CalendarContract.Events.CALENDAR_ID, 1) // 1 is the primary calendar
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            }
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)

            // Step 4: Return a success message.
            if (uri != null) {
                "Successfully created event '$title'."
            } else {
                "Failed to create event '$title'."
            }
        } catch(e: Exception){
            "Encountered error while creating calendar event : ${e.message}"
        }

    }
}