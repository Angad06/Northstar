package com.eza.hyperglow.bridge;

import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

/** Compiled equivalent of ISpicyLyricBridge.aidl for HyperGlow lockscreen/AOD integration. */
public interface ISpicyLyricBridge extends IInterface {
    String DESCRIPTOR = "com.eza.hyperglow.bridge.ISpicyLyricBridge";

    void publishState(Bundle state) throws RemoteException;

    void publishDocument(Bundle metadata, ParcelFileDescriptor document) throws RemoteException;

    void clearState(String producerId, long generation) throws RemoteException;

    abstract class Stub extends Binder implements ISpicyLyricBridge {
        static final int TRANSACTION_publishState = IBinder.FIRST_CALL_TRANSACTION;
        static final int TRANSACTION_publishDocument = IBinder.FIRST_CALL_TRANSACTION + 1;
        static final int TRANSACTION_clearState = IBinder.FIRST_CALL_TRANSACTION + 2;

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        public static ISpicyLyricBridge asInterface(IBinder obj) {
            if (obj == null) return null;
            IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
            if (iin instanceof ISpicyLyricBridge) return (ISpicyLyricBridge) iin;
            return new Proxy(obj);
        }

        @Override
        public IBinder asBinder() {
            return this;
        }

        @Override
        public boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                reply.writeString(DESCRIPTOR);
                return true;
            }
            switch (code) {
                case TRANSACTION_publishState: {
                    data.enforceInterface(DESCRIPTOR);
                    Bundle state = data.readInt() != 0 ? Bundle.CREATOR.createFromParcel(data) : null;
                    publishState(state);
                    return true;
                }
                case TRANSACTION_publishDocument: {
                    data.enforceInterface(DESCRIPTOR);
                    Bundle metadata = data.readInt() != 0 ? Bundle.CREATOR.createFromParcel(data) : null;
                    ParcelFileDescriptor pfd = data.readInt() != 0
                            ? ParcelFileDescriptor.CREATOR.createFromParcel(data) : null;
                    publishDocument(metadata, pfd);
                    return true;
                }
                case TRANSACTION_clearState: {
                    data.enforceInterface(DESCRIPTOR);
                    clearState(data.readString(), data.readLong());
                    return true;
                }
                default:
                    return super.onTransact(code, data, reply, flags);
            }
        }

        private static final class Proxy implements ISpicyLyricBridge {
            private final IBinder remote;

            Proxy(IBinder remote) {
                this.remote = remote;
            }

            @Override
            public IBinder asBinder() {
                return remote;
            }

            @Override
            public void publishState(Bundle state) throws RemoteException {
                Parcel data = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    if (state != null) {
                        data.writeInt(1);
                        state.writeToParcel(data, 0);
                    } else {
                        data.writeInt(0);
                    }
                    remote.transact(TRANSACTION_publishState, data, null, IBinder.FLAG_ONEWAY);
                } finally {
                    data.recycle();
                }
            }

            @Override
            public void publishDocument(Bundle metadata, ParcelFileDescriptor document) throws RemoteException {
                Parcel data = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    if (metadata != null) {
                        data.writeInt(1);
                        metadata.writeToParcel(data, 0);
                    } else {
                        data.writeInt(0);
                    }
                    if (document != null) {
                        data.writeInt(1);
                        document.writeToParcel(data, 0);
                    } else {
                        data.writeInt(0);
                    }
                    remote.transact(TRANSACTION_publishDocument, data, null, IBinder.FLAG_ONEWAY);
                } finally {
                    data.recycle();
                }
            }

            @Override
            public void clearState(String producerId, long generation) throws RemoteException {
                Parcel data = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeString(producerId);
                    data.writeLong(generation);
                    remote.transact(TRANSACTION_clearState, data, null, IBinder.FLAG_ONEWAY);
                } finally {
                    data.recycle();
                }
            }
        }
    }
}
