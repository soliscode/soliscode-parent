package com.soliscode.it;

class GreeterContractTest implements GreeterContract {

    @Override
    public Greeter greeter() {
        return new Greeter();
    }
}
