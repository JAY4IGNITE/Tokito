const test = require("node:test");
const assert = require("node:assert");
const { lanAddresses } = require("../src/net");

const nic = (address, internal = false) => ({ family: "IPv4", address, internal });

test("the Wi-Fi address comes first; container, WSL and link-local ones last or never", () => {
  const list = lanAddresses({
    "vEthernet (WSL)": [nic("172.28.80.1")],
    "Ethernet 2": [nic("169.254.10.2")],
    "Wi-Fi": [nic("192.168.1.20")],
    docker0: [nic("172.17.0.1")],
    lo: [nic("127.0.0.1", true)],
    "Loopback Pseudo-Interface 1": [{ family: "IPv6", address: "::1", internal: true }]
  }, "");
  assert.deepStrictEqual(list, ["192.168.1.20", "172.28.80.1", "172.17.0.1"]);
});

test("PUBLIC_HOSTS replaces the guess (needed in a container)", () => {
  assert.deepStrictEqual(lanAddresses({ eth0: [nic("172.18.0.2")] }, " 192.168.0.9 , 10.0.0.4 "), ["192.168.0.9", "10.0.0.4"]);
});
