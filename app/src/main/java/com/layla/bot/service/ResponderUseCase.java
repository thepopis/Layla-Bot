package com.layla.bot.service;

import android.os.Handler;

import com.layla.bot.accessibility.ChatWriter;
import com.layla.bot.data.IaRepository;
import com.layla.bot.domain.PromptBuilder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ResponderUseCase {

    private static final int LARGO_MAXIMO =