package com.example.ondevicemcp.agent

import org.json.JSONObject

interface AgentTool {

    //name of the tool
    val name: String
    //description of the tool and what it does
    val description: String

    //suspend is from kotlin's coroutine f/w, basically allowing
    //long running tasks to run without freezing the UI,
    //sort of like asynchronous task
    //=========
    //@params JSONObject will be used to pass structured data from
    //SLM to the agentic tool
    //=========
    //return type: String. Returns a string like 'scheduled your event'
    //and so on
    suspend fun execute(params: JSONObject): String
}