package com.musafirex.gs37.herolauncher;
public final class GS37BattleProtocolTest {
    public static void main(String[] args){
        GS37BattleProtocol.Session s=GS37BattleProtocol.create("GS37 | Test 名");
        GS37BattleProtocol.Session decoded=GS37BattleProtocol.parse(s.qr());
        if(!s.service.equals(decoded.service)||!s.token.equals(decoded.token)||!s.host.equals(decoded.host))throw new AssertionError("QR");
        GS37BattleProtocol.Peer p=GS37BattleProtocol.parseHello(decoded,GS37BattleProtocol.hello(s,new GS37BattleProtocol.Peer("gs001",6)));
        if(p.phase!=6||!p.pack.equals("gs001"))throw new AssertionError("Peer");
        try{GS37BattleProtocol.parseHello(GS37BattleProtocol.create("Other"),GS37BattleProtocol.hello(s,p));throw new AssertionError("Wrong session accepted");}catch(IllegalArgumentException expected){}
        try{GS37BattleProtocol.parse("not a QR");throw new AssertionError("Wrong QR accepted");}catch(IllegalArgumentException expected){}
        try{new GS37BattleProtocol.Peer("gs001",7);throw new AssertionError("Bad phase");}catch(IllegalArgumentException expected){}
        System.out.println("GS37BattleProtocol: 5 checks passed");
    }
}
