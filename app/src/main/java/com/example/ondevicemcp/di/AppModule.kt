package com.example.ondevicemcp.di

import com.example.ondevicemcp.agent.AgentTool
import com.example.ondevicemcp.tools.CalendarTool
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule{
    @Binds
    @IntoSet
    abstract fun bindCalendarTool(tool: CalendarTool): AgentTool
}