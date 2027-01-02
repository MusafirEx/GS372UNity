package com.musafirex.gs37.herolauncher;

import java.util.Base64;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

/** A short-lived QR invites a single local RFCOMM session; no save data in the QR. */
final class GS37BattleProtocol {
    static final String VERSION="GS37B1";
    static final class Session {
        final UUID service,token;
        final String host;
        Session(UUID service,UUID token,String host){this.service=service;this.token=token;this.host=host;}
        String qr(){return VERSION+"|"+service+"|"+token+"|"+Base64.getUrlEncoder().withoutPadding().encodeToString(host.getBytes(StandardCharsets.UTF_8));}
    }
    static final class Peer {
        final String pack;final int phase;
        Peer(String pack,int phase){
            if(pack==null||!pack.matches("gs[0-9]{3}")||phase<1||phase>6)throw new IllegalArgumentException("Invalid hero");
            this.pack=pack;this.phase=phase;
        }
        String label(){return pack+" • P"+phase;}
    }
    static Session create(String host){
        if(host==null||host.trim().isEmpty()||host.getBytes(StandardCharsets.UTF_8).length>120)throw new IllegalArgumentException("Invalid Bluetooth name");
        return new Session(UUID.randomUUID(),UUID.randomUUID(),host);
    }
    static Session parse(String text){
        if(text==null||text.length()>512)throw new IllegalArgumentException("Invalid QR");
        String[] a=text.split("\\|",-1);
        if(a.length!=4||!VERSION.equals(a[0]))throw new IllegalArgumentException("Not a Battle QR");
        UUID service=UUID.fromString(a[1]),token=UUID.fromString(a[2]);
        String host=new String(Base64.getUrlDecoder().decode(a[3]),StandardCharsets.UTF_8);
        if(host.trim().isEmpty()||host.getBytes(StandardCharsets.UTF_8).length>120)throw new IllegalArgumentException("Invalid Bluetooth name");
        return new Session(service,token,host);
    }
    static String hello(Session s,Peer p){return VERSION+"|"+s.token+"|"+p.pack+"|"+p.phase;}
    static Peer parseHello(Session s,String message){
        if(message==null||message.length()>128)throw new IllegalArgumentException("Invalid invitation");
        String[] a=message.split("\\|",-1);
        if(a.length!=4||!VERSION.equals(a[0])||!s.token.toString().equals(a[1]))throw new IllegalArgumentException("Session mismatch");
        return new Peer(a[2],Integer.parseInt(a[3]));
    }
}
