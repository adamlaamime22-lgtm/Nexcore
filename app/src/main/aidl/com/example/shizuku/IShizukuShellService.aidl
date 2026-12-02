package com.example.shizuku;

interface IShizukuShellService {
    void destroy();
    String execCommand(String command);
    int execCommandExitCode(String command);
}
